package sn.farmerai.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import sn.farmerai.model.User;
import sn.farmerai.model.VerificationCode;
import sn.farmerai.repository.OtpRequestLimitRepository;
import sn.farmerai.repository.RefreshTokenRepository;
import sn.farmerai.repository.UserRepository;
import sn.farmerai.repository.VerificationCodeRepository;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminPromotionAndIdentityTest {

    @Mock private VerificationCodeRepository verificationCodeRepository;
    @Mock private OtpRequestLimitRepository otpRequestLimitRepository;
    @Mock private UserRepository userRepository;
    @Mock private OtpCryptoService otpCryptoService;
    @Mock private OtpSenderRouter otpSenderRouter;
    @Mock private TurnstileVerificationService turnstileService;
    @Mock private GuestTrackingService guestTrackingService;
    @Mock private SessionAuthService sessionAuthService;
    @Mock private RefreshTokenRepository refreshTokenRepository;

    private OtpAuthService otpAuthService;

    private final String adminPhone = "771234567";

    @BeforeEach
    void setUp() {
        otpAuthService = new OtpAuthService(
                verificationCodeRepository,
                otpRequestLimitRepository,
                userRepository,
                otpCryptoService,
                otpSenderRouter,
                turnstileService,
                guestTrackingService,
                sessionAuthService,
                refreshTokenRepository
        );
        // ADMIN_TELEPHONES contient le numéro avec préfixe international +221
        ReflectionTestUtils.setField(otpAuthService, "adminTelephonesRaw", "+221771234567, 789999999");
        ReflectionTestUtils.setField(otpAuthService, "expirationMinutes", 5);
        ReflectionTestUtils.setField(otpAuthService, "maxTentatives", 5);
    }

    @Test
    @DisplayName("Promotion ADMIN uniquement si la possession du numéro est prouvée par OTP")
    void promotionAdmin_quandOtpVerifie_succes() {
        VerificationCode code = VerificationCode.builder()
                .telephone(adminPhone)
                .codeHash("hash123")
                .tentatives(0)
                .consomme(false)
                .dateExpiration(LocalDateTime.now().plusMinutes(5))
                .build();

        User user = User.builder()
                .id(1L)
                .telephone(adminPhone)
                .role(User.Role.AGRICULTEUR) // Avant OTP : simple agriculteur
                .build();

        when(verificationCodeRepository.findTopByTelephoneAndConsommeFalseAndDateExpirationAfterOrderByDateCreationDesc(eq(adminPhone), any()))
                .thenReturn(Optional.of(code));
        when(otpCryptoService.verifierOtp(adminPhone, "123456", "hash123")).thenReturn(true);
        when(userRepository.findFirstByTelephoneIn(anyCollection())).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        otpAuthService.verifierCodeOtp(adminPhone, "123456", null);

        // La possession a été prouvée : le rôle doit passer ADMIN
        assertThat(user.getRole()).isEqualTo(User.Role.ADMIN);
        verify(userRepository).save(argThat(u -> u.getRole() == User.Role.ADMIN));
    }

    @Test
    @DisplayName("Prise de compte anticipée contrée : à la vérification OTP, mot de passe antérieur supprimé et tokens révoqués")
    void priseDeCompteAnticipee_supprimeMotDePasseEtRevoqueTokens() {
        VerificationCode code = VerificationCode.builder()
                .telephone(adminPhone)
                .codeHash("hash123")
                .tentatives(0)
                .consomme(false)
                .dateExpiration(LocalDateTime.now().plusMinutes(5))
                .build();

        // Le compte avait été préalablement créé par un tiers malveillant avec un mot de passe
        User user = User.builder()
                .id(42L)
                .telephone(adminPhone)
                .motDePasseHash("$2a$10$maliciousPasswordHashSetByAttacker")
                .role(User.Role.AGRICULTEUR)
                .build();

        when(verificationCodeRepository.findTopByTelephoneAndConsommeFalseAndDateExpirationAfterOrderByDateCreationDesc(eq(adminPhone), any()))
                .thenReturn(Optional.of(code));
        when(otpCryptoService.verifierOtp(adminPhone, "123456", "hash123")).thenReturn(true);
        when(userRepository.findFirstByTelephoneIn(anyCollection())).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        otpAuthService.verifierCodeOtp(adminPhone, "123456", null);

        // Mot de passe antérieur impérativement effacé
        assertThat(user.getMotDePasseHash()).isNull();
        // Tous les refresh tokens antérieurs de l'attaquant sont révoqués
        verify(refreshTokenRepository).revoquerTousPourUtilisateur(42L);
    }

    @Test
    @DisplayName("Rétrogradation immédiate si le numéro a été retiré de ADMIN_TELEPHONES")
    void retrogradationAdmin_siRetireDeLaVariable() {
        // Variable ne contient plus 771234567
        ReflectionTestUtils.setField(otpAuthService, "adminTelephonesRaw", "780000000");

        VerificationCode code = VerificationCode.builder()
                .telephone(adminPhone)
                .codeHash("hash123")
                .tentatives(0)
                .consomme(false)
                .dateExpiration(LocalDateTime.now().plusMinutes(5))
                .build();

        User user = User.builder()
                .id(1L)
                .telephone(adminPhone)
                .role(User.Role.ADMIN) // Était ADMIN auparavant
                .build();

        when(verificationCodeRepository.findTopByTelephoneAndConsommeFalseAndDateExpirationAfterOrderByDateCreationDesc(eq(adminPhone), any()))
                .thenReturn(Optional.of(code));
        when(otpCryptoService.verifierOtp(adminPhone, "123456", "hash123")).thenReturn(true);
        when(userRepository.findFirstByTelephoneIn(anyCollection())).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        otpAuthService.verifierCodeOtp(adminPhone, "123456", null);

        // Doit être rétrogradé en AGRICULTEUR
        assertThat(user.getRole()).isEqualTo(User.Role.AGRICULTEUR);
    }

    @Test
    @DisplayName("Normalisation uniforme du numéro sénégalais avec différents formats d'entrée")
    void normalisationTelephone_formatsDivers() {
        assertThat(PhoneNumberNormalizer.normalize("+221 77 123 45 67")).isEqualTo("771234567");
        assertThat(PhoneNumberNormalizer.normalize("00221 77-123-45-67")).isEqualTo("771234567");
        assertThat(PhoneNumberNormalizer.normalize("221771234567")).isEqualTo("771234567");
        assertThat(PhoneNumberNormalizer.normalize("771234567")).isEqualTo("771234567");
    }
}
