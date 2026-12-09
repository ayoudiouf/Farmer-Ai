package sn.farmerai.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import sn.farmerai.config.ClientIpResolver;
import sn.farmerai.rag.RagConseilService;
import sn.farmerai.service.GuestTrackingService;

import java.util.Map;

@RestController
@RequestMapping("/api/conseils")
@RequiredArgsConstructor
public class ConseilController {

    private final RagConseilService ragConseilService;
    private final GuestTrackingService guestTrackingService;
    private final sn.farmerai.config.ClientIpResolver clientIpResolver;
    private final sn.farmerai.repository.ChatLogRepository chatLogRepository;
    private final sn.farmerai.service.CurrentUserResolver currentUserResolver;

    public record DemandeConseil(
            @NotBlank String question,
            String langue,
            String guestDeviceId
    ) {}

    @PostMapping("/demander")
    public ResponseEntity<?> demander(
            @RequestBody DemandeConseil demande,
            @AuthenticationPrincipal UserDetails userDetails,
            HttpServletRequest request) {

        // Si non authentifié : contrôle du quota invité
        if (userDetails == null) {
            String clientIp = clientIpResolver.resolveClientIp(request);
            GuestTrackingService.QuotaStatus quota = guestTrackingService.verifierQuota(
                    demande.guestDeviceId(), clientIp, GuestTrackingService.TypeEssai.QUESTION_CHAT);

            if (!quota.autorise()) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
                        Map.of("code", "QUOTA_EPUISE", "message", quota.motifRefus())
                );
            }
        }

        String langue = (demande.langue() == null || demande.langue().isBlank()) ? "français" : demande.langue();
        RagConseilService.ReponseConseil reponse = ragConseilService.repondre(demande.question(), langue);

        // Journalisation de la question pour les statistiques admin (canal uniquement, respect de la vie privée)
        try {
            Long userId = currentUserResolver.resolveUser(userDetails)
                    .map(sn.farmerai.model.User::getId)
                    .orElse(null);
            chatLogRepository.save(sn.farmerai.model.ChatLog.builder().canal("WEB").langue(langue).userId(userId).build());
        } catch (Exception ignored) {}

        // Si invité, incrémente la consommation de quota
        if (userDetails == null && demande.guestDeviceId() != null) {
            String clientIp = clientIpResolver.resolveClientIp(request);
            guestTrackingService.enregistrerEssai(demande.guestDeviceId(), clientIp, GuestTrackingService.TypeEssai.QUESTION_CHAT);
        }

        return ResponseEntity.ok(reponse);
    }
}
