package sn.farmerai.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.farmerai.model.OtpRequestLimit;
import sn.farmerai.model.User;
import sn.farmerai.model.VerificationCode;
import sn.farmerai.repository.OtpRequestLimitRepository;
import sn.farmerai.repository.UserRepository;
import sn.farmerai.repository.VerificationCodeRepository;

import java.security.SecureRandom;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class OtpAuthService {

    private final VerificationCodeRepository verificationCodeRepository;
    private final OtpRequestLimitRepository otpRequestLimitRepository;
    private final UserRepository userRepository;
    private final OtpCryptoService otpCryptoService;
    private final OtpSenderRouter otpSenderRouter;
    private final TurnstileVerificationService turnstileService;
    private final GuestTrackingService guestTrackingService;
    private final SessionAuthService sessionAuthService;
    private final sn.farmerai.repository.RefreshTokenRepository refreshTokenRepository;

    @Value("${app.admin.telephones:}")
    private String adminTelephonesRaw;

    @Value("${app.auth.otp.expiration-minutes:5}")
    private int expirationMinutes;

    @Value("${app.auth.otp.max-tentatives:5}")
    private int maxTentatives;

    @Value("${app.auth.otp.max-envois-par-heure:3}")
    private int maxEnvoisParHeure;

    @Value("${app.auth.otp.max-envois-quotidien-global:500}")
    private int maxEnvoisGlobalJour;

    private final SecureRandom secureRandom = new SecureRandom();

    public record DemandeOtpResult(boolean succes, String message) {}

    /**
     * Envoi d'un code OTP avec anti-bot Turnstile et contrôle anti-fraude strict.
     */
    @Transactional
    public DemandeOtpResult demanderCodeOtp(String telephoneBrut, String turnstileToken, String clientIp, String canal) {
        String telephone = normaliserTelephone(telephoneBrut);
        if (telephone == null || telephone.length() < 7) {
            return new DemandeOtpResult(false, "Numéro de téléphone invalide.");
        }

        // 1. Vérification anti-bot Cloudflare Turnstile
        if (!turnstileService.validerToken(turnstileToken, clientIp)) {
            return new DemandeOtpResult(false, "Échec de validation de sécurité anti-robot. Veuillez réessayer.");
        }

        // 2. Contrôle du plafond quotidien global (anti-fraude & maîtrise des coûts SMS)
        LocalDateTime debutJournee = LocalDateTime.now().toLocalDate().atStartOfDay();
        long totalJournee = otpRequestLimitRepository.compterTotalDemandesJournee(debutJournee);
        if (totalJournee >= maxEnvoisGlobalJour) {
            log.error("ALERTE CRITIQUE : Plafond quotidien global d'envoi OTP atteint ({}) !", totalJournee);
            return new DemandeOtpResult(false, "Le service d'envoi SMS est temporairement saturé pour aujourd'hui. Veuillez réessayer plus tard.");
        }

        // 3. Contrôle rate-limit par numéro (max 3/heure)
        LocalDateTime uneHeureAvant = LocalDateTime.now().minusHours(1);
        long envoisNumero = otpRequestLimitRepository.compterDemandesRecentes(telephone, "PHONE", uneHeureAvant);
        if (envoisNumero >= maxEnvoisParHeure) {
            log.warn("Trop de demandes OTP pour le numéro {}", OtpCryptoService.masquerTelephone(telephone));
            return new DemandeOtpResult(false, "Trop de tentatives d'envoi pour ce numéro. Veuillez patienter une heure.");
        }

        // 4. Contrôle rate-limit par IP (max 10/heure)
        long envoisIp = otpRequestLimitRepository.compterDemandesRecentes(clientIp, "IP", uneHeureAvant);
        if (envoisIp >= 10) {
            log.warn("Trop de demandes OTP depuis l'IP {}", clientIp);
            return new DemandeOtpResult(false, "Trop de demandes depuis votre connexion réseau. Veuillez patienter.");
        }

        // 5. Invalidation de tous les anciens codes non consommés pour ce numéro
        verificationCodeRepository.invaliderAnciensCodes(telephone);

        // 6. Génération du code à 6 chiffres
        int codeInt = 100000 + secureRandom.nextInt(900000);
        String codeClair = String.valueOf(codeInt);
        String codeHash = otpCryptoService.hashOtp(telephone, codeClair);

        VerificationCode verificationCode = VerificationCode.builder()
                .telephone(telephone)
                .codeHash(codeHash)
                .canal(canal != null ? canal.toUpperCase() : "SMS")
                .dateExpiration(LocalDateTime.now().plusMinutes(expirationMinutes))
                .tentatives(0)
                .consomme(false)
                .build();

        verificationCodeRepository.save(verificationCode);

        // Enregistrement des compteurs de rate limiting
        otpRequestLimitRepository.save(OtpRequestLimit.builder()
                .identifiant(telephone)
                .typeIdentifiant("PHONE")
                .fenetreTemps(LocalDateTime.now())
                .build());

        otpRequestLimitRepository.save(OtpRequestLimit.builder()
                .identifiant(clientIp)
                .typeIdentifiant("IP")
                .fenetreTemps(LocalDateTime.now())
                .build());

        // 7. Envoi via le routeur (SMS ou WhatsApp)
        boolean envoye = otpSenderRouter.envoyerOtp(telephone, codeClair, canal);
        if (!envoye) {
            return new DemandeOtpResult(false, "Impossible d'acheminer le code par " + canal + ". Veuillez réessayer.");
        }

        return new DemandeOtpResult(true, "Code de vérification envoyé avec succès.");
    }

    /**
     * Vérification du code OTP avec comparaison en temps constant et gestion des tentatives.
     */
    @Transactional
    public SessionAuthService.SessionResult verifierCodeOtp(String telephoneBrut, String codeSaisi, String guestDeviceId) {
        String telephone = normaliserTelephone(telephoneBrut);
        if (telephone == null || codeSaisi == null || codeSaisi.trim().length() != 6) {
            throw new IllegalArgumentException("Numéro ou format de code invalide (6 chiffres attendus).");
        }

        VerificationCode code = verificationCodeRepository
                .findTopByTelephoneAndConsommeFalseAndDateExpirationAfterOrderByDateCreationDesc(telephone, LocalDateTime.now())
                .orElseThrow(() -> new SecurityException("Code de vérification expiré ou inexistant. Veuillez en demander un nouveau."));

        // Blocage après dépassement des tentatives
        if (code.getTentatives() >= maxTentatives) {
            code.setConsomme(true); // Bloque définitivement le code
            verificationCodeRepository.save(code);
            throw new SecurityException("Nombre maximal de tentatives atteint. Veuillez demander un nouveau code.");
        }

        // Incrémentation de la tentative
        code.setTentatives(code.getTentatives() + 1);

        // Vérification en temps constant
        boolean valide = otpCryptoService.verifierOtp(telephone, codeSaisi, code.getCodeHash());
        if (!valide) {
            verificationCodeRepository.save(code);
            int restants = maxTentatives - code.getTentatives();
            throw new SecurityException("Code de vérification incorrect (" + restants + " essai(s) restant(s)).");
        }

        // Code validé avec succès
        code.setConsomme(true);
        verificationCodeRepository.save(code);

        // Récupération ou création automatique du compte (recherche multi-variantes pour compatibilité)
        User user = userRepository.findFirstByTelephoneIn(PhoneNumberNormalizer.getVariants(telephone))
                .orElseGet(() -> {
                    log.info("Création automatique du compte pour le numéro {}", OtpCryptoService.masquerTelephone(telephone));
                    User nouveau = User.builder()
                            .telephone(telephone)
                            .langue(User.LangueLocale.FRANCAIS)
                            .role(User.Role.AGRICULTEUR)
                            .build();
                    return userRepository.save(nouveau);
                });

        // 1. SÉCURITÉ ANTI-PRISE DE COMPTE ANTICIPÉE :
        // Si le compte avait un mot de passe antérieur ou d'anciennes sessions sans que la possession du numéro
        // n'ait été prouvée par OTP, suppression immédiate du mot de passe et révocation de tous les refresh tokens.
        if (user.getMotDePasseHash() != null) {
            log.warn("Sécurité anti-prise de compte : suppression du mot de passe antérieur non vérifié pour l'utilisateur #{}", user.getId());
            user.setMotDePasseHash(null);
            if (user.getId() != null) {
                refreshTokenRepository.revoquerTousPourUtilisateur(user.getId());
            }
        }

        // Standardisation du numéro stocké
        if (!telephone.equals(user.getTelephone())) {
            user.setTelephone(telephone);
        }

        // 2. GESTION STRICTE DU RÔLE ADMIN (Preuve de possession prouvée par OTP) :
        boolean doitEtreAdmin = estAdminTelephone(telephone);
        if (doitEtreAdmin && user.getRole() != User.Role.ADMIN) {
            log.info("Promotion au rôle ADMIN suite à preuve de possession OTP pour {}", OtpCryptoService.masquerTelephone(telephone));
            user.setRole(User.Role.ADMIN);
        } else if (!doitEtreAdmin && user.getRole() == User.Role.ADMIN) {
            log.info("Rétrogradation du rôle ADMIN en AGRICULTEUR (numéro retiré de ADMIN_TELEPHONES) pour {}", OtpCryptoService.masquerTelephone(telephone));
            user.setRole(User.Role.AGRICULTEUR);
        }

        user = userRepository.save(user);

        // Rattachement des diagnostics invités au compte
        if (guestDeviceId != null && !guestDeviceId.isBlank()) {
            guestTrackingService.rattacherDonneesAuCompte(guestDeviceId, user);
        }

        // Émission de la session (Access Token en mémoire + Refresh Token en Cookie)
        return sessionAuthService.creerSession(user);
    }

    public boolean estAdminTelephone(String telephone) {
        if (telephone == null || adminTelephonesRaw == null || adminTelephonesRaw.isBlank()) {
            return false;
        }
        String normCandidat = PhoneNumberNormalizer.normalize(telephone);
        if (normCandidat == null || normCandidat.isBlank()) {
            return false;
        }
        String[] parts = adminTelephonesRaw.split(",");
        for (String part : parts) {
            String normPart = PhoneNumberNormalizer.normalize(part);
            if (normPart != null && !normPart.isBlank() && normPart.equals(normCandidat)) {
                return true;
            }
        }
        return false;
    }

    public static String normaliserTelephone(String telephone) {
        return PhoneNumberNormalizer.normalize(telephone);
    }
}
