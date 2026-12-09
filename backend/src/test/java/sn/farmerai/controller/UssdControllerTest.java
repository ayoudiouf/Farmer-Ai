package sn.farmerai.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import sn.farmerai.rag.RagConseilService;
import sn.farmerai.repository.ChatLogRepository;
import sn.farmerai.repository.UssdSessionRepository;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UssdControllerTest {

    @Mock private RagConseilService ragConseilService;
    @Mock private UssdSessionRepository ussdSessionRepository;
    @Mock private ChatLogRepository chatLogRepository;
    @Mock private sn.farmerai.service.CurrentUserResolver currentUserResolver;

    @InjectMocks
    private UssdController ussdController;

    private final String validSecret = "secret-ussd-12345";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(ussdController, "configuredSecret", validSecret);
    }

    @Test
    @DisplayName("Refus de l'appel USSD si le secret est absent ou erroné")
    void appelUssd_refuse_siSecretInvalide() {
        ResponseEntity<String> response = ussdController.callback("sess-1", "771234567", "", "wrong-secret", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).contains("Accès non autorisé");
        verifyNoInteractions(ussdSessionRepository);
    }

    @Test
    @DisplayName("Refus de l'appel USSD si USSD_WEBHOOK_SECRET n'est pas configuré sur le serveur")
    void appelUssd_refuse_siSecretServeurNonConfigure() {
        ReflectionTestUtils.setField(ussdController, "configuredSecret", "");

        ResponseEntity<String> response = ussdController.callback("sess-1", "771234567", "", "any-secret", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).contains("temporairement indisponible");
    }

    @Test
    @DisplayName("Session USSD en plusieurs étapes : comptée une seule fois (déduplication)")
    void sessionUssd_multiplesEtapes_enregistreeUneSeuleFois() {
        String sessionId = "sess-multi-step-99";

        // Étape 0 : la session n'existe pas encore
        when(ussdSessionRepository.existsBySessionId(sessionId)).thenReturn(false);

        ResponseEntity<String> r0 = ussdController.callback(sessionId, "771234567", "", validSecret, null);
        assertThat(r0.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r0.getBody()).startsWith("CON Bienvenue");
        verify(ussdSessionRepository, times(1)).save(any());

        // Étape 1 : l'utilisateur choisit 1 (Conseil), la session existe déjà en base
        when(ussdSessionRepository.existsBySessionId(sessionId)).thenReturn(true);

        ResponseEntity<String> r1 = ussdController.callback(sessionId, "771234567", "1", validSecret, null);
        assertThat(r1.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r1.getBody()).startsWith("CON Quelle culture");

        // Étape 2 : l'utilisateur saisit la culture
        when(ragConseilService.repondre(anyString(), anyString()))
                .thenReturn(new RagConseilService.ReponseConseil("Traitement mildiou", List.of()));

        ResponseEntity<String> r2 = ussdController.callback(sessionId, "771234567", "1*tomate", validSecret, null);
        assertThat(r2.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r2.getBody()).startsWith("END Traitement mildiou");

        // Vérification cruciale : save n'a été appelé qu'une seule fois au total
        verify(ussdSessionRepository, times(1)).save(any());
        // Et le chatLog pour le canal USSD a été enregistré
        verify(chatLogRepository, times(1)).save(any());
    }

    @Test
    @DisplayName("V4 : la session USSD et la question sont rattachées au compte du numéro, sans stocker le numéro")
    void appelUssd_rattacheLaSessionAuCompte() {
        sn.farmerai.model.User compte = sn.farmerai.model.User.builder().id(42L).telephone("771234567").build();
        when(currentUserResolver.findByIdentifier("+221771234567")).thenReturn(java.util.Optional.of(compte));
        when(ussdSessionRepository.existsBySessionId("sess-v4")).thenReturn(false);
        when(ragConseilService.repondre(anyString(), anyString()))
                .thenReturn(new RagConseilService.ReponseConseil("Semis en juin", List.of()));

        ussdController.callback("sess-v4", "+221771234567", "1*mil", validSecret, null);

        org.mockito.ArgumentCaptor<sn.farmerai.model.UssdSession> session =
                org.mockito.ArgumentCaptor.forClass(sn.farmerai.model.UssdSession.class);
        verify(ussdSessionRepository).save(session.capture());
        assertThat(session.getValue().getUserId()).isEqualTo(42L);

        org.mockito.ArgumentCaptor<sn.farmerai.model.ChatLog> log =
                org.mockito.ArgumentCaptor.forClass(sn.farmerai.model.ChatLog.class);
        verify(chatLogRepository).save(log.capture());
        assertThat(log.getValue().getUserId()).isEqualTo(42L);
    }
}
