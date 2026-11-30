package sn.farmerai.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import sn.farmerai.model.User;
import sn.farmerai.model.VerificationCode;
import sn.farmerai.repository.OtpRequestLimitRepository;
import sn.farmerai.repository.UserRepository;
import sn.farmerai.repository.VerificationCodeRepository;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OtpAuthServiceTest {

    @Mock
    private VerificationCodeRepository verificationCodeRepository;

    @Mock
    private OtpRequestLimitRepository otpRequestLimitRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private OtpCryptoService otpCryptoService;

    @Mock
    private OtpSenderRouter otpSenderRouter;

    @Mock
    private TurnstileVerificationService turnstileService;

    @Mock
    private GuestTrackingService guestTrackingService;

    @Mock
    private SessionAuthService sessionAuthService;

    @Mock
    private sn.farmerai.repository.RefreshTokenRepository refreshTokenRepository;

    @InjectMocks
    private OtpAuthService otpAuthService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(otpAuthService, "expirationMinutes", 5);
        ReflectionTestUtils.setField(otpAuthService, "maxTentatives", 5);
        ReflectionTestUtils.setField(otpAuthService, "maxEnvoisParHeure", 3);
        ReflectionTestUtils.setField(otpAuthService, "maxEnvoisGlobalJour", 500);
    }

    @Test
    @DisplayName("Ancien code invalidé : l'appel à demanderCodeOtp invalide les précédents codes non consommés")
    void testAnciensCodesInvalides() {
        when(turnstileService.validerToken(any(), any())).thenReturn(true);
        when(otpRequestLimitRepository.compterTotalDemandesJournee(any())).thenReturn(10L);
        when(otpRequestLimitRepository.compterDemandesRecentes(anyString(), anyString(), any())).thenReturn(0L);
        when(otpCryptoService.hashOtp(anyString(), anyString())).thenReturn("hashedCode");
        when(otpSenderRouter.envoyerOtp(anyString(), anyString(), any())).thenReturn(true);

        var res = otpAuthService.demanderCodeOtp("771234567", "dummy-turnstile", "127.0.0.1", "SMS");

        assertTrue(res.succes());
        // Vérifie l'invalidation atomique des anciens codes
        verify(verificationCodeRepository).invaliderAnciensCodes("771234567");
        verify(verificationCodeRepository).save(any(VerificationCode.class));
    }

    @Test
    @DisplayName("Code expiré : la vérification échoue avec SecurityException")
    void testCodeExpire() {
        when(verificationCodeRepository.findTopByTelephoneAndConsommeFalseAndDateExpirationAfterOrderByDateCreationDesc(
                eq("771234567"), any(LocalDateTime.class)))
                .thenReturn(Optional.empty());

        assertThrows(SecurityException.class, () ->
                otpAuthService.verifierCodeOtp("771234567", "123456", "device-1")
        );
    }

    @Test
    @DisplayName("Faux code : incrémente les tentatives et renvoie SecurityException")
    void testFauxCodeIncrementeTentatives() {
        VerificationCode code = VerificationCode.builder()
                .telephone("771234567")
                .codeHash("hashAttendu")
                .tentatives(0)
                .consomme(false)
                .dateExpiration(LocalDateTime.now().plusMinutes(5))
                .build();

        when(verificationCodeRepository.findTopByTelephoneAndConsommeFalseAndDateExpirationAfterOrderByDateCreationDesc(
                eq("771234567"), any(LocalDateTime.class)))
                .thenReturn(Optional.of(code));
        when(otpCryptoService.verifierOtp("771234567", "999999", "hashAttendu")).thenReturn(false);

        SecurityException ex = assertThrows(SecurityException.class, () ->
                otpAuthService.verifierCodeOtp("771234567", "999999", "device-1")
        );

        assertEquals(1, code.getTentatives());
        verify(verificationCodeRepository).save(code);
        assertTrue(ex.getMessage().contains("Code de vérification incorrect"));
    }

    @Test
    @DisplayName("5 tentatives : après 5 faux codes, le code est bloqué et consommé")
    void testBlocageApres5Tentatives() {
        VerificationCode code = VerificationCode.builder()
                .telephone("771234567")
                .codeHash("hashAttendu")
                .tentatives(5) // Déjà 5 tentatives
                .consomme(false)
                .dateExpiration(LocalDateTime.now().plusMinutes(5))
                .build();

        when(verificationCodeRepository.findTopByTelephoneAndConsommeFalseAndDateExpirationAfterOrderByDateCreationDesc(
                eq("771234567"), any(LocalDateTime.class)))
                .thenReturn(Optional.of(code));

        SecurityException ex = assertThrows(SecurityException.class, () ->
                otpAuthService.verifierCodeOtp("771234567", "123456", "device-1")
        );

        assertTrue(code.getConsomme());
        verify(verificationCodeRepository).save(code);
        assertTrue(ex.getMessage().contains("Nombre maximal de tentatives atteint"));
    }

    @Test
    @DisplayName("Code valide : consommé, compte créé/récupéré, diagnostics rattachés et session émise")
    void testCodeValideSucces() {
        VerificationCode code = VerificationCode.builder()
                .telephone("771234567")
                .codeHash("bonHash")
                .tentatives(1)
                .consomme(false)
                .dateExpiration(LocalDateTime.now().plusMinutes(5))
                .build();

        when(verificationCodeRepository.findTopByTelephoneAndConsommeFalseAndDateExpirationAfterOrderByDateCreationDesc(
                eq("771234567"), any(LocalDateTime.class)))
                .thenReturn(Optional.of(code));
        when(otpCryptoService.verifierOtp("771234567", "123456", "bonHash")).thenReturn(true);

        User user = User.builder().id(10L).telephone("771234567").build();
        when(userRepository.findFirstByTelephoneIn(anyCollection())).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenReturn(user);

        SessionAuthService.SessionResult fakeSession = new SessionAuthService.SessionResult("jwt-token", null, user);
        when(sessionAuthService.creerSession(user)).thenReturn(fakeSession);

        var session = otpAuthService.verifierCodeOtp("771234567", "123456", "device-guest-1");

        assertNotNull(session);
        assertTrue(code.getConsomme());
        verify(verificationCodeRepository).save(code);
        verify(guestTrackingService).rattacherDonneesAuCompte("device-guest-1", user);
        verify(sessionAuthService).creerSession(user);
    }
}
