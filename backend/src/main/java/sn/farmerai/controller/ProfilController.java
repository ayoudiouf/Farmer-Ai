package sn.farmerai.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import sn.farmerai.dto.ProfilDtos.*;
import sn.farmerai.model.User;
import sn.farmerai.repository.UserRepository;
import sn.farmerai.service.PhotoStorageService;

import java.io.IOException;

import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.MediaType;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.servlet.HandlerMapping;
import jakarta.servlet.http.HttpServletRequest;
import sn.farmerai.service.CurrentUserResolver;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class ProfilController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PhotoStorageService photoStorageService;
    private final CurrentUserResolver currentUserResolver;

    private User utilisateurConnecte() {
        return currentUserResolver.resolveCurrentUser()
                .orElseThrow(() -> new RuntimeException("Utilisateur introuvable ou non authentifié"));
    }

    @GetMapping("/me")
    public ProfilResponse monProfil() {
        User user = utilisateurConnecte();
        return new ProfilResponse(
                user.getTelephone(),
                user.getNomComplet(),
                user.getRegion(),
                user.getLangue() != null ? user.getLangue().name() : null,
                user.getPhotoUrl()
        );
    }

    @PutMapping("/me")
    public ResponseEntity<?> mettreAJourProfil(@RequestBody MettreAJourProfilRequest req) {
        User user = utilisateurConnecte();

        if (req.nomComplet() != null && !req.nomComplet().isBlank()) {
            user.setNomComplet(req.nomComplet());
        }
        if (req.region() != null) {
            user.setRegion(req.region());
        }
        if (req.langue() != null) {
            user.setLangue(User.LangueLocale.valueOf(req.langue()));
        }

        userRepository.save(user);
        return ResponseEntity.ok(monProfil());
    }

    @PutMapping("/me/mot-de-passe")
    public ResponseEntity<?> changerMotDePasse(@RequestBody ChangerMotDePasseRequest req) {
        User user = utilisateurConnecte();

        if (user.getRole() == User.Role.ADMIN) {
            return ResponseEntity.badRequest().body("Les administrateurs se connectent exclusivement par OTP/Google.");
        }

        if (user.getMotDePasseHash() != null && !passwordEncoder.matches(req.ancienMotDePasse(), user.getMotDePasseHash())) {
            return ResponseEntity.badRequest().body("Ancien mot de passe incorrect.");
        }

        user.setMotDePasseHash(passwordEncoder.encode(req.nouveauMotDePasse()));
        userRepository.save(user);
        return ResponseEntity.ok("Mot de passe mis à jour.");
    }

    @PostMapping(value = "/me/photo", consumes = "multipart/form-data")
    public ResponseEntity<?> uploaderPhoto(@RequestParam("photo") MultipartFile photo) throws IOException {
        User user = utilisateurConnecte();
        String cheminRelatif = photoStorageService.sauvegarder(photo);
        user.setPhotoUrl(cheminRelatif);
        userRepository.save(user);
        return ResponseEntity.ok(monProfil());
    }

    @GetMapping(value = "/photo/**")
    public ResponseEntity<Resource> getPhotoProfil(HttpServletRequest request) {
        String fullPath = (String) request.getAttribute(HandlerMapping.PATH_WITHIN_HANDLER_MAPPING_ATTRIBUTE);
        String bestMatchPattern = (String) request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        String cheminRelatif = new AntPathMatcher().extractPathWithinPattern(bestMatchPattern, fullPath);

        try {
            Path file = photoStorageService.charger(cheminRelatif);
            Resource resource = new UrlResource(file.toUri());
            String contentType = Files.probeContentType(file);
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType != null ? contentType : "image/jpeg"))
                    .body(resource);
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }
}