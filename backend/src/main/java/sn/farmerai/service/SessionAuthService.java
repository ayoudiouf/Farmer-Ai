package sn.farmerai.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.farmerai.config.JwtUtil;
import sn.farmerai.model.RefreshToken;
import sn.farmerai.model.User;
import sn.farmerai.repository.RefreshTokenRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class SessionAuthService {

    public record SessionResult(
            String accessToken,
            ResponseCookie refreshCookie,
            User user
    ) {}

    public static class ReplayAttackException extends SecurityException {
        public ReplayAttackException(String message) {
            super(message);
        }
    }

    private final JwtUtil jwtUtil;
    private final RefreshTokenRepository refreshTokenRepository;
    private final sn.farmerai.repository.UserRepository userRepository;

    @Value("${app.auth.refresh-token-expiration-ms:2592000000}") // 30 jours
    private long refreshExpirationMs;

    @Value("${app.auth.cookie-secure:false}")
    private boolean cookieSecure;

    @Value("${app.auth.cookie-domain:}")
    private String cookieDomain;

    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * Crée une nouvelle session complète (Access Token + Refresh Token tournant en cookie).
     */
    @Transactional
    public SessionResult creerSession(User user) {
        String identifiant = user.getTelephone() != null ? user.getTelephone() : user.getEmail();
        String accessToken = jwtUtil.generateToken(identifiant);

        String rawRefreshToken = genererChaineAleatoire(48);
        String tokenHash = hashToken(rawRefreshToken);

        LocalDateTime expiration = LocalDateTime.now().plusSeconds(refreshExpirationMs / 1000);

        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .tokenHash(tokenHash)
                .dateExpiration(expiration)
                .revoque(false)
                .build();

        refreshTokenRepository.save(refreshToken);

        // Dernière connexion (vue admin) : mise à jour ciblée de la seule colonne derniere_connexion
        if (user.getId() != null) {
            LocalDateTime maintenant = LocalDateTime.now();
            user.setDerniereConnexion(maintenant);
            userRepository.marquerConnexion(user.getId(), maintenant);
        }

        ResponseCookie cookie = creerCookieRefreshToken(rawRefreshToken, refreshExpirationMs / 1000);
        return new SessionResult(accessToken, cookie, user);
    }

    /**
     * Rotation de Refresh Token avec détection de rejeu (Anti-Replay Attack).
     * Si un token déjà révoqué est présenté, toute la chaîne de tokens de l'utilisateur est révoquée.
     */
    @Transactional
    public SessionResult rafraichirSession(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new SecurityException("Jeton de rafraîchissement absent.");
        }

        String tokenHash = hashToken(rawRefreshToken);

        // Recherche du token (même s'il est déjà révoqué)
        Optional<RefreshToken> tokenOpt = refreshTokenRepository.findAll().stream()
                .filter(t -> t.getTokenHash().equals(tokenHash))
                .findFirst();

        if (tokenOpt.isEmpty()) {
            throw new SecurityException("Jeton de rafraîchissement inconnu.");
        }

        RefreshToken token = tokenOpt.get();

        // DÉTECTION D'ATTAQUE PAR REJEU (REPLAY ATTACK) AVEC DÉLAI DE GRÂCE (BCP OAuth 2.0)
        if (Boolean.TRUE.equals(token.getRevoque())) {
            // Si le token révoqué a un successeur actif créé il y a moins de 15 secondes (requêtes concurrentes / onglets),
            // on renvoie la session active au lieu d'invalider tout le compte
            LocalDateTime fenetreGrace = LocalDateTime.now().minusSeconds(15);
            Optional<RefreshToken> tokenActif = refreshTokenRepository.findAll().stream()
                    .filter(t -> t.getUser().getId().equals(token.getUser().getId())
                            && !Boolean.TRUE.equals(t.getRevoque())
                            && !t.isExpired()
                            && t.getDateCreation().isAfter(fenetreGrace))
                    .findFirst();

            if (tokenActif.isPresent()) {
                log.info("Délai de grâce rotation : requête concurrente acceptée pour l'utilisateur #{}", token.getUser().getId());
                User user = token.getUser();
                String loginIdentifier = user.getTelephone() != null ? user.getTelephone() : user.getEmail();
                String accessToken = jwtUtil.generateToken(loginIdentifier);
                ResponseCookie cookie = creerCookieRefreshToken(tokenActif.get().getTokenHash(), refreshExpirationMs / 1000);
                return new SessionResult(accessToken, cookie, user);
            }

            log.error("ALERTE SÉCURITÉ : Tentative de réutilisation d'un Refresh Token révoqué pour l'utilisateur #{} ! Révocation de toute la session.",
                    token.getUser().getId());
            // Révocation de TOUTE la chaîne de sessions pour cet utilisateur
            refreshTokenRepository.revoquerTousPourUtilisateur(token.getUser().getId());
            throw new ReplayAttackException("Tentative de réutilisation de jeton détectée. Session invalidée.");
        }

        if (token.isExpired()) {
            token.setRevoque(true);
            refreshTokenRepository.save(token);
            throw new SecurityException("Jeton de rafraîchissement expiré.");
        }

        // 1. Révocation de l'ancien token utilisé (Rotation)
        token.setRevoque(true);
        refreshTokenRepository.save(token);

        // 2. Émission d'un nouveau token tournant
        User user = token.getUser();
        return creerSession(user);
    }

    /**
     * Révocation lors du logout.
     */
    @Transactional
    public ResponseCookie deconnecter(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            String tokenHash = hashToken(rawRefreshToken);
            refreshTokenRepository.findAll().stream()
                    .filter(t -> t.getTokenHash().equals(tokenHash))
                    .findFirst()
                    .ifPresent(t -> {
                        t.setRevoque(true);
                        refreshTokenRepository.save(t);
                    });
        }
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from("refreshToken", "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/api/auth")
                .maxAge(0);
        if (cookieDomain != null && !cookieDomain.isBlank()) {
            builder.domain(cookieDomain);
        }
        return builder.build();
    }

    private ResponseCookie creerCookieRefreshToken(String tokenValue, long maxAgeSeconds) {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from("refreshToken", tokenValue)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/api/auth")
                .maxAge(maxAgeSeconds);
        if (cookieDomain != null && !cookieDomain.isBlank()) {
            builder.domain(cookieDomain);
        }
        return builder.build();
    }

    private String genererChaineAleatoire(int bytesCount) {
        byte[] bytes = new byte[bytesCount];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            throw new IllegalStateException("Erreur hashage Refresh Token", e);
        }
    }
}
