package sn.farmerai.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import sn.farmerai.config.ClientIpResolver;
import sn.farmerai.config.JwtUtil;
import sn.farmerai.dto.AuthDtos.*;
import sn.farmerai.model.User;
import sn.farmerai.repository.UserRepository;
import sn.farmerai.service.GoogleAuthService;
import sn.farmerai.service.GuestTrackingService;
import sn.farmerai.service.OtpAuthService;
import sn.farmerai.service.SessionAuthService;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private final OtpAuthService otpAuthService;
    private final GoogleAuthService googleAuthService;
    private final SessionAuthService sessionAuthService;
    private final GuestTrackingService guestTrackingService;
    private final ClientIpResolver clientIpResolver;
    private final UserRepository userRepository;
    private final JwtUtil jwtUtil;

    /**
     * Envoi d'un code OTP par SMS (défaut) ou WhatsApp avec vérification Turnstile.
     */
    @PostMapping("/otp/envoyer")
    public ResponseEntity<?> envoyerOtp(@Valid @RequestBody DemandeOtpRequest req, HttpServletRequest request) {
        String clientIp = clientIpResolver.resolveClientIp(request);
        OtpAuthService.DemandeOtpResult result = otpAuthService.demanderCodeOtp(
                req.telephone(),
                req.turnstileToken(),
                clientIp,
                req.canal()
        );

        if (!result.succes()) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of("message", result.message()));
        }

        return ResponseEntity.ok(Map.of("message", result.message()));
    }

    /**
     * Vérification du code OTP, création ou connexion du compte, émission de l'Access Token et du Refresh Cookie.
     */
    @PostMapping("/otp/verifier")
    public ResponseEntity<?> verifierOtp(@Valid @RequestBody VerifierOtpRequest req) {
        try {
            SessionAuthService.SessionResult session = otpAuthService.verifierCodeOtp(
                    req.telephone(),
                    req.code(),
                    req.guestDeviceId()
            );

            AuthSessionResponse responseDto = buildSessionResponse(session.user(), session.accessToken());

            return ResponseEntity.ok()
                    .header(HttpHeaders.SET_COOKIE, session.refreshCookie().toString())
                    .body(responseDto);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", e.getMessage()));
        }
    }

    /**
     * Connexion Google One Tap avec fusion sécurisée et émission de session.
     */
    @PostMapping("/google")
    public ResponseEntity<?> connexionGoogle(@Valid @RequestBody GoogleAuthRequest req) {
        try {
            GoogleAuthService.GoogleUserPayload googleData = googleAuthService.validerIdToken(req.idToken());
            User user = googleAuthService.authentifierOuCreer(googleData, req.telephoneAssocie());

            // Rattachement éventuel des diagnostics invités
            if (req.guestDeviceId() != null && !req.guestDeviceId().isBlank()) {
                guestTrackingService.rattacherDonneesAuCompte(req.guestDeviceId(), user);
            }

            SessionAuthService.SessionResult session = sessionAuthService.creerSession(user);
            AuthSessionResponse responseDto = buildSessionResponse(session.user(), session.accessToken());

            return ResponseEntity.ok()
                    .header(HttpHeaders.SET_COOKIE, session.refreshCookie().toString())
                    .body(responseDto);
        } catch (GoogleAuthService.FusionAmbigueException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("code", "FUSION_AMBIGUE", "message", e.getMessage()));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            log.error("Erreur connexion Google : {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("message", "Erreur lors de l'authentification Google."));
        }
    }

    /**
     * Rotation de session : échange du Refresh Token en cookie contre un nouvel Access Token court.
     * Protection CSRF : exigence d'un en-tête personnalisé ou vérification SameSite=Lax.
     */
    @PostMapping("/refresh")
    public ResponseEntity<?> rafraichirSession(
            @CookieValue(name = "refreshToken", required = false) String refreshToken,
            @RequestHeader(name = "X-Requested-With", required = false) String requestedWith) {

        if (refreshToken == null || refreshToken.isBlank()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Aucun jeton de session trouvé."));
        }

        try {
            SessionAuthService.SessionResult session = sessionAuthService.rafraichirSession(refreshToken);
            AuthSessionResponse responseDto = buildSessionResponse(session.user(), session.accessToken());

            return ResponseEntity.ok()
                    .header(HttpHeaders.SET_COOKIE, session.refreshCookie().toString())
                    .body(responseDto);
        } catch (SessionAuthService.ReplayAttackException e) {
            // Replay attack : on détruit le cookie côté client immédiatement
            ResponseCookie deadCookie = sessionAuthService.deconnecter(null);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.SET_COOKIE, deadCookie.toString())
                    .body(Map.of("code", "REPLAY_DETECTED", "message", e.getMessage()));
        } catch (SecurityException e) {
            ResponseCookie deadCookie = sessionAuthService.deconnecter(refreshToken);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.SET_COOKIE, deadCookie.toString())
                    .body(Map.of("message", e.getMessage()));
        }
    }

    /**
     * Déconnexion sécurisée : révocation du Refresh Token et destruction du cookie HttpOnly.
     */
    @PostMapping("/logout")
    public ResponseEntity<?> deconnexion(@CookieValue(name = "refreshToken", required = false) String refreshToken) {
        ResponseCookie deadCookie = sessionAuthService.deconnecter(refreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, deadCookie.toString())
                .body(Map.of("message", "Déconnexion réussie."));
    }

    /**
     * Onboarding rapide après première connexion (Prénom, Région, Culture principale).
     */
    @PutMapping("/onboarding")
    public ResponseEntity<?> completerOnboarding(
            @Valid @RequestBody OnboardingRequest req,
            @AuthenticationPrincipal UserDetails userDetails) {

        if (userDetails == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        User user = currentUserResolver.resolveUser(userDetails)
                .orElse(null);

        if (user == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        if (req.nomComplet() != null && !req.nomComplet().isBlank()) {
            user.setNomComplet(req.nomComplet());
        }
        if (req.region() != null && !req.region().isBlank()) {
            user.setRegion(req.region());
        }
        if (req.culturePrincipale() != null && !req.culturePrincipale().isBlank()) {
            user.setCulturePrincipale(req.culturePrincipale());
        }

        userRepository.save(user);
        return ResponseEntity.ok(Map.of("message", "Profil mis à jour avec succès."));
    }

    private final sn.farmerai.service.CurrentUserResolver currentUserResolver;

    /**
     * Profil de l'utilisateur authentifié (incluant son rôle ADMIN/AGRICULTEUR), sans mot de passe.
     */
    @GetMapping("/me")
    public ResponseEntity<?> getMonProfil(@AuthenticationPrincipal UserDetails userDetails) {
        User user = currentUserResolver.resolveUser(userDetails)
                .orElse(null);

        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        boolean onboardingComplete = user.getNomComplet() != null && !user.getNomComplet().isBlank()
                && user.getRegion() != null && !user.getRegion().isBlank();

        UserSummaryDto dto = new UserSummaryDto(
                user.getId(),
                user.getTelephone(),
                user.getEmail(),
                user.getNomComplet(),
                user.getCulturePrincipale(),
                user.getRegion(),
                user.getRole() != null ? user.getRole().name() : "AGRICULTEUR",
                onboardingComplete
        );
        return ResponseEntity.ok(dto);
    }

    private AuthSessionResponse buildSessionResponse(User user, String accessToken) {
        boolean onboardingComplete = user.getNomComplet() != null && !user.getNomComplet().isBlank()
                && user.getRegion() != null && !user.getRegion().isBlank();

        return new AuthSessionResponse(
                user.getId(),
                accessToken,
                user.getTelephone(),
                user.getEmail(),
                user.getNomComplet(),
                user.getCulturePrincipale(),
                user.getRegion(),
                user.getRole() != null ? user.getRole().name() : "AGRICULTEUR",
                onboardingComplete
        );
    }
}
