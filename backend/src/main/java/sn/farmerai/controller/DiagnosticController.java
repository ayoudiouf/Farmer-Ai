package sn.farmerai.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import sn.farmerai.config.ClientIpResolver;
import sn.farmerai.model.Diagnostic;
import sn.farmerai.model.User;
import sn.farmerai.rag.ClaudeVisionDiagnosticService;
import sn.farmerai.repository.DiagnosticRepository;
import sn.farmerai.repository.UserRepository;
import sn.farmerai.service.CnnDiagnosticClient;
import sn.farmerai.service.GuestTrackingService;
import sn.farmerai.service.PhotoStorageService;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/diagnostics")
@RequiredArgsConstructor
public class DiagnosticController {

    private final DiagnosticRepository diagnosticRepository;
    private final UserRepository userRepository;
    private final ClaudeVisionDiagnosticService claudeVisionDiagnosticService;
    private final CnnDiagnosticClient cnnDiagnosticClient;
    private final PhotoStorageService photoStorageService;
    private final GuestTrackingService guestTrackingService;
    private final ClientIpResolver clientIpResolver;
    private final sn.farmerai.service.CurrentUserResolver currentUserResolver;

    @PostMapping(value = "/analyser", consumes = "multipart/form-data")
    public ResponseEntity<?> analyserPhoto(
            @RequestParam("photo") MultipartFile photo,
            @RequestParam("culture") String culture,
            @RequestHeader(value = "X-Guest-Device-Id", required = false) String headerDeviceId,
            @RequestParam(value = "guestDeviceId", required = false) String paramDeviceId,
            HttpServletRequest request) {

        String guestDeviceId = (headerDeviceId != null && !headerDeviceId.isBlank()) ? headerDeviceId : paramDeviceId;

        // Identification stricte via le jeton de sécurité (le serveur résout l'utilisateur, jamais de userId client)
        User agriculteur = currentUserResolver.resolveCurrentUser().orElse(null);

        // Si non connecté : contrôle strict du quota invité (max 2 diagnostics photo)
        if (agriculteur == null) {
            String clientIp = clientIpResolver.resolveClientIp(request);
            GuestTrackingService.QuotaStatus quota = guestTrackingService.verifierQuota(
                    guestDeviceId, clientIp, GuestTrackingService.TypeEssai.DIAGNOSTIC_PHOTO);

            if (!quota.autorise()) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
                        new ErreurDiagnostic("QUOTA_EPUISE", quota.motifRefus())
                );
            }
        }

        // Approche hybride robuste : tentative via le microservice CNN local, fallback sur Claude Vision
        CnnDiagnosticClient.CnnResult resultat = null;
        try {
            resultat = cnnDiagnosticClient.analyser(photo, culture);
        } catch (Exception ignored) {}

        if (resultat == null || "service_indisponible".equals(resultat.maladieDetectee())) {
            resultat = claudeVisionDiagnosticService.diagnostiquer(photo, culture);
        }

        if (!resultat.estUnePlante()) {
            return ResponseEntity.status(422).body(
                    new ErreurDiagnostic("PHOTO_INVALIDE", resultat.recommandation())
            );
        }

        String cheminPhoto;
        try {
            cheminPhoto = photoStorageService.sauvegarder(photo);
        } catch (IOException e) {
            return ResponseEntity.internalServerError().body("Erreur lors de l'enregistrement de la photo.");
        }

        Diagnostic diagnostic = Diagnostic.builder()
                .agriculteur(agriculteur)
                .guestDeviceId(agriculteur == null ? guestDeviceId : null)
                .cultureConcernee(culture)
                .urlPhoto(cheminPhoto)
                .maladieDetectee(resultat.maladieDetectee())
                .indiceConfiance(resultat.indiceConfiance())
                .recommandation(resultat.recommandation())
                .build();

        Diagnostic sauvegarde = diagnosticRepository.save(diagnostic);

        // Si invité, on enregistre la consommation de quota
        if (agriculteur == null) {
            String clientIp = clientIpResolver.resolveClientIp(request);
            guestTrackingService.enregistrerEssai(guestDeviceId, clientIp, GuestTrackingService.TypeEssai.DIAGNOSTIC_PHOTO);
        }

        return ResponseEntity.ok(toDto(sauvegarde));
    }

    /**
     * Récupère l'historique des diagnostics de l'utilisateur connecté via son jeton (isolation stricte).
     */
    @GetMapping("/mes-diagnostics")
    public ResponseEntity<?> mesDiagnostics() {
        User user = currentUserResolver.resolveCurrentUser().orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        List<sn.farmerai.dto.DiagnosticDtos.DiagnosticResponseDto> dtos = diagnosticRepository
                .findByAgriculteur_IdOrderByDateAnalyseDesc(user.getId())
                .stream()
                .map(this::toDto)
                .toList();

        return ResponseEntity.ok(dtos);
    }

    /**
     * Récupère l'historique d'un invité non rattaché via l'en-tête X-Guest-Device-Id.
     */
    @GetMapping("/mes-diagnostics/invite")
    public ResponseEntity<?> mesDiagnosticsInvite(@RequestHeader(value = "X-Guest-Device-Id", required = false) String guestDeviceId) {
        if (guestDeviceId == null || guestDeviceId.isBlank()) {
            return ResponseEntity.badRequest().body("En-tête X-Guest-Device-Id requis.");
        }
        List<sn.farmerai.dto.DiagnosticDtos.DiagnosticResponseDto> dtos = diagnosticRepository
                .findByGuestDeviceIdOrderByDateAnalyseDesc(guestDeviceId)
                .stream()
                .filter(d -> d.getAgriculteur() == null) // Seulement si non encore rattaché à un compte
                .map(this::toDto)
                .toList();

        return ResponseEntity.ok(dtos);
    }

    /**
     * Visualisation sécurisée de la photo d'un diagnostic :
     * Un utilisateur ne peut voir que sa propre photo, un admin a accès, et un invité via son en-tête.
     * Dès qu'un diagnostic est rattaché à un compte, le guestDeviceId ne donne plus accès.
     */
    @GetMapping("/{id}/photo")
    public ResponseEntity<org.springframework.core.io.Resource> getPhotoDiagnostic(
            @PathVariable Long id,
            @RequestHeader(value = "X-Guest-Device-Id", required = false) String guestDeviceId) {

        Diagnostic diagnostic = diagnosticRepository.findById(id).orElse(null);
        if (diagnostic == null) {
            return ResponseEntity.notFound().build();
        }

        User userConnecte = currentUserResolver.resolveCurrentUser().orElse(null);
        boolean estAdmin = currentUserResolver.isCurrentUserAdmin();

        boolean autorise = false;

        // Cas 1 : Diagnostic rattaché à un utilisateur enregistré
        if (diagnostic.getAgriculteur() != null) {
            if (estAdmin) {
                autorise = true;
            } else if (userConnecte != null && diagnostic.getAgriculteur().getId().equals(userConnecte.getId())) {
                autorise = true;
            }
            // IMPORTANT : Si rattaché à un compte, le guestDeviceId NE donne PLUS accès.
        } else {
            // Cas 2 : Diagnostic invité (aucun agriculteur rattaché)
            if (estAdmin) {
                autorise = true;
            } else if (guestDeviceId != null && guestDeviceId.equals(diagnostic.getGuestDeviceId())) {
                autorise = true;
            }
        }

        if (!autorise) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        try {
            java.nio.file.Path file = photoStorageService.charger(diagnostic.getUrlPhoto());
            org.springframework.core.io.Resource resource = new org.springframework.core.io.UrlResource(file.toUri());
            String contentType = java.nio.file.Files.probeContentType(file);
            return ResponseEntity.ok()
                    .contentType(org.springframework.http.MediaType.parseMediaType(contentType != null ? contentType : "image/jpeg"))
                    .body(resource);
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }

    private sn.farmerai.dto.DiagnosticDtos.DiagnosticResponseDto toDto(Diagnostic d) {
        return new sn.farmerai.dto.DiagnosticDtos.DiagnosticResponseDto(
                d.getId(),
                d.getCultureConcernee(),
                d.getMaladieDetectee(),
                d.getIndiceConfiance(),
                d.getRecommandation(),
                "/api/diagnostics/" + d.getId() + "/photo",
                d.getDateAnalyse()
        );
    }
}

record ErreurDiagnostic(String code, String message) {}
