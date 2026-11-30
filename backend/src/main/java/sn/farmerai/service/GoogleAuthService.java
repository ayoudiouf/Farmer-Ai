package sn.farmerai.service;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.farmerai.model.User;
import sn.farmerai.repository.UserRepository;

import java.util.Collections;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class GoogleAuthService {

    private final UserRepository userRepository;

    @Value("${app.auth.google.client-id:}")
    private String googleClientId;

    public record GoogleUserPayload(
            String googleId,
            String email,
            boolean emailVerified,
            String nomComplet,
            String photoUrl
    ) {}

    public static class FusionAmbigueException extends RuntimeException {
        public FusionAmbigueException(String message) {
            super(message);
        }
    }

    /**
     * Valide cryptographiquement le jeton Google Identity Services (One Tap).
     */
    public GoogleUserPayload validerIdToken(String idTokenString) {
        if (idTokenString == null || idTokenString.isBlank()) {
            throw new IllegalArgumentException("Jeton Google ID manquant.");
        }

        try {
            GoogleIdTokenVerifier verifier = new GoogleIdTokenVerifier.Builder(
                    new NetHttpTransport(),
                    GsonFactory.getDefaultInstance())
                    .setAudience(googleClientId != null && !googleClientId.isBlank()
                            ? Collections.singletonList(googleClientId)
                            : null)
                    .build();

            GoogleIdToken idToken = verifier.verify(idTokenString);
            if (idToken == null) {
                throw new SecurityException("Jeton Google ID invalide ou expiré.");
            }

            GoogleIdToken.Payload payload = idToken.getPayload();
            boolean emailVerified = Boolean.TRUE.equals(payload.getEmailVerified());

            return new GoogleUserPayload(
                    payload.getSubject(),
                    payload.getEmail(),
                    emailVerified,
                    (String) payload.get("name"),
                    (String) payload.get("picture")
            );
        } catch (SecurityException | IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.error("Erreur validation jeton Google : {}", e.getMessage());
            throw new SecurityException("Impossible de vérifier le jeton Google.");
        }
    }

    /**
     * Authentifie, associe ou crée l'utilisateur avec gestion stricte de la fusion de comptes.
     */
    @Transactional
    public User authentifierOuCreer(GoogleUserPayload googleData, String telephoneAssocie) {
        // 1. Vérification par Google ID direct
        Optional<User> existantParGoogleId = userRepository.findByGoogleId(googleData.googleId());
        if (existantParGoogleId.isPresent()) {
            return existantParGoogleId.get();
        }

        // 2. Recherche par email (autorisé UNIQUEMENT si email_verified == true)
        Optional<User> existantParEmail = Optional.empty();
        if (googleData.email() != null && googleData.emailVerified()) {
            existantParEmail = userRepository.findByEmail(googleData.email());
        }

        // 3. Recherche éventuelle par téléphone si fourni
        Optional<User> existantParTelephone = Optional.empty();
        if (telephoneAssocie != null && !telephoneAssocie.isBlank()) {
            existantParTelephone = userRepository.findByTelephone(telephoneAssocie);
        }

        // 4. Détection d'ambiguïté : deux comptes distincts correspondent déjà
        if (existantParEmail.isPresent() && existantParTelephone.isPresent()) {
            if (!existantParEmail.get().getId().equals(existantParTelephone.get().getId())) {
                log.warn("Tentative de fusion ambiguë : un compte existe avec l'email et un autre distinct avec le téléphone.");
                throw new FusionAmbigueException(
                        "Deux comptes distincts existent déjà pour cet email et ce numéro. " +
                        "Veuillez vous connecter d'abord avec votre numéro pour effectuer la liaison."
                );
            }
        }

        // 5. Fusion sur compte existant par email vérifié
        if (existantParEmail.isPresent()) {
            User user = existantParEmail.get();
            log.info("Fusion de compte Google sur le compte existant #{} (email vérifié).", user.getId());
            user.setGoogleId(googleData.googleId());
            if (user.getPhotoUrl() == null && googleData.photoUrl() != null) {
                user.setPhotoUrl(googleData.photoUrl());
            }
            if ((user.getNomComplet() == null || user.getNomComplet().isBlank()) && googleData.nomComplet() != null) {
                user.setNomComplet(googleData.nomComplet());
            }
            return userRepository.save(user);
        }

        // 6. Fusion sur compte existant par téléphone si fourni
        if (existantParTelephone.isPresent()) {
            User user = existantParTelephone.get();
            log.info("Association du compte Google #{} au compte existant par téléphone.", user.getId());
            user.setGoogleId(googleData.googleId());
            if (googleData.emailVerified()) {
                user.setEmail(googleData.email());
            }
            if (user.getPhotoUrl() == null && googleData.photoUrl() != null) {
                user.setPhotoUrl(googleData.photoUrl());
            }
            return userRepository.save(user);
        }

        // 7. Création d'un nouvel utilisateur
        log.info("Création d'un nouveau compte utilisateur via Google : {}", googleData.email());
        User nouveau = User.builder()
                .googleId(googleData.googleId())
                .email(googleData.emailVerified() ? googleData.email() : null)
                .nomComplet(googleData.nomComplet())
                .photoUrl(googleData.photoUrl())
                .langue(User.LangueLocale.FRANCAIS)
                .role(User.Role.AGRICULTEUR)
                .build();

        return userRepository.save(nouveau);
    }
}
