package sn.farmerai.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import sn.farmerai.config.JwtUtil;
import sn.farmerai.model.RefreshToken;
import sn.farmerai.model.User;
import sn.farmerai.repository.RefreshTokenRepository;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SessionAuthServiceTest {

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private sn.farmerai.repository.UserRepository userRepository;

    @InjectMocks
    private SessionAuthService sessionAuthService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(sessionAuthService, "refreshExpirationMs", 2592000000L); // 30j
        ReflectionTestUtils.setField(sessionAuthService, "cookieSecure", false);
    }

    @Test
    @DisplayName("Création de session : émet un access token et un cookie HttpOnly SameSite=Lax")
    void testCreerSession() {
        User user = User.builder().id(1L).telephone("771234567").build();
        when(jwtUtil.generateToken("771234567")).thenReturn("access-token-jwt");

        var session = sessionAuthService.creerSession(user);

        assertNotNull(session);
        assertEquals("access-token-jwt", session.accessToken());
        assertNotNull(session.refreshCookie());
        assertTrue(session.refreshCookie().isHttpOnly());
        assertEquals("Lax", session.refreshCookie().getSameSite());
        assertEquals("/api/auth", session.refreshCookie().getPath());
        verify(refreshTokenRepository).save(any(RefreshToken.class));
        // V4 : la dernière connexion est enregistrée pour la vue admin
        verify(userRepository).marquerConnexion(eq(1L), any(java.time.LocalDateTime.class));
        assertNotNull(user.getDerniereConnexion());
    }

    @Test
    @DisplayName("Rotation de token : l'ancien est révoqué et un nouveau est émis")
    void testRotationRefreshTokenSucces() {
        User user = User.builder().id(5L).telephone("772223344").build();
        String rawToken = "my-valid-refresh-token-xyz";

        String hash = ReflectionTestUtils.invokeMethod(sessionAuthService, "hashToken", rawToken);

        RefreshToken token = RefreshToken.builder()
                .id(100L)
                .user(user)
                .tokenHash(hash)
                .dateExpiration(LocalDateTime.now().plusDays(10))
                .revoque(false) // non révoqué
                .build();

        when(refreshTokenRepository.findAll()).thenReturn(List.of(token));
        when(jwtUtil.generateToken(anyString())).thenReturn("new-access-token");

        var nouvelleSession = sessionAuthService.rafraichirSession(rawToken);

        assertNotNull(nouvelleSession);
        assertTrue(token.getRevoque()); // L'ancien a été révoqué !
        verify(refreshTokenRepository, atLeastOnce()).save(token); // Sauvegarde de l'ancien révoqué
        verify(refreshTokenRepository, atLeastOnce()).save(argThat(t -> t.getId() == null || !t.getId().equals(100L))); // Sauvegarde du nouveau
    }

    @Test
    @DisplayName("Replay Attack : la réutilisation d'un token révoqué révoque TOUTE la chaîne de session de l'utilisateur")
    void testReplayAttackDetecteeEtChaineRevoquee() {
        User user = User.builder().id(88L).telephone("779998877").build();
        String stolenRawToken = "stolen-already-used-refresh-token";

        String hash = ReflectionTestUtils.invokeMethod(sessionAuthService, "hashToken", stolenRawToken);

        RefreshToken tokenRevoque = RefreshToken.builder()
                .id(200L)
                .user(user)
                .tokenHash(hash)
                .dateExpiration(LocalDateTime.now().plusDays(5))
                .revoque(true) // DÉJÀ RÉVOQUÉ !
                .build();

        when(refreshTokenRepository.findAll()).thenReturn(List.of(tokenRevoque));

        assertThrows(SessionAuthService.ReplayAttackException.class, () ->
                sessionAuthService.rafraichirSession(stolenRawToken)
        );

        // Vérifie que TOUS les tokens de l'utilisateur sont révoqués immédiatement !
        verify(refreshTokenRepository).revoquerTousPourUtilisateur(88L);
    }

    @Test
    @DisplayName("Délai de grâce inter-onglets : une requête concurrente reçue juste après rotation reçoit la session active")
    void testGracePeriodConcurrentRefresh() {
        User user = User.builder().id(99L).telephone("779991122").build();
        String concurrentRawToken = "concurrent-refresh-token";
        String hash = ReflectionTestUtils.invokeMethod(sessionAuthService, "hashToken", concurrentRawToken);

        RefreshToken tokenRevoque = RefreshToken.builder()
                .id(300L)
                .user(user)
                .tokenHash(hash)
                .dateExpiration(LocalDateTime.now().plusDays(5))
                .revoque(true)
                .build();

        RefreshToken tokenActifSuccesseur = RefreshToken.builder()
                .id(301L)
                .user(user)
                .tokenHash("hash_successeur_actif")
                .dateExpiration(LocalDateTime.now().plusDays(30))
                .dateCreation(LocalDateTime.now().minusSeconds(2)) // créé il y a 2 secondes
                .revoque(false)
                .build();

        when(refreshTokenRepository.findAll()).thenReturn(List.of(tokenRevoque, tokenActifSuccesseur));
        when(jwtUtil.generateToken("779991122")).thenReturn("active-access-token");

        var session = sessionAuthService.rafraichirSession(concurrentRawToken);

        assertNotNull(session);
        assertEquals("active-access-token", session.accessToken());
        verify(refreshTokenRepository, never()).revoquerTousPourUtilisateur(99L);
    }
}
