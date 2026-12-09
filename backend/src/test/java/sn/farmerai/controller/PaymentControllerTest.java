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
import sn.farmerai.model.Abonnement;
import sn.farmerai.repository.AbonnementRepository;
import sn.farmerai.service.CurrentUserResolver;
import sn.farmerai.service.PaymentService;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    @Mock private PaymentService paymentService;
    @Mock private AbonnementRepository abonnementRepository;
    @Mock private CurrentUserResolver currentUserResolver;

    @InjectMocks
    private PaymentController paymentController;

    private static final String MASTER_KEY = "test_paydunya_secret_master_key";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(paymentController, "configuredMasterKey", MASTER_KEY);
    }

    private String calculateSha512(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-512");
        byte[] bytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    @Test
    @DisplayName("Webhook PayDunya : Rejet avec 403 si le hash SHA-512 est absent ou invalide")
    void webhook_rejetSiHashInvalide() {
        Map<String, String> params = Map.of(
                "data[token]", "inv_123",
                "data[hash]", "faux_hash_invalide"
        );

        ResponseEntity<String> response = paymentController.webhook(params, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).isEqualTo("INVALID_HASH");
        verifyNoInteractions(paymentService);
        verifyNoInteractions(abonnementRepository);
    }

    @Test
    @DisplayName("Webhook PayDunya : Rejet avec 402 si la confirmation API échoue ou le montant ne correspond pas")
    void webhook_rejetSiConfirmationApiEchoue() throws Exception {
        String validHash = calculateSha512(MASTER_KEY);
        Map<String, String> params = Map.of(
                "data[token]", "inv_token_999",
                "data[hash]", validHash
        );

        Abonnement abonnement = new Abonnement();
        abonnement.setId(10L);
        abonnement.setPlan("mensuel");
        abonnement.setReferencePaiement("inv_token_999");
        abonnement.setStatut("en_attente");

        when(abonnementRepository.findByReferencePaiement("inv_token_999")).thenReturn(Optional.of(abonnement));
        when(paymentService.verifierEtConfirmerPaiement("inv_token_999", 1500)).thenReturn(false);

        ResponseEntity<String> response = paymentController.webhook(params, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PAYMENT_REQUIRED);
        assertThat(response.getBody()).isEqualTo("CONFIRMATION_FAILED");
        assertThat(abonnement.getStatut()).isEqualTo("en_attente");
        verify(abonnementRepository, never()).save(any());
    }

    @Test
    @DisplayName("Webhook PayDunya : Validation complète (Hash SHA-512 + Confirmation API 15000 FCFA annuel) -> 200 OK")
    void webhook_succesAvecConfirmationApi() throws Exception {
        String validHash = calculateSha512(MASTER_KEY);
        Map<String, String> params = Map.of(
                "data[token]", "inv_token_annuel",
                "data[hash]", validHash
        );

        Abonnement abonnement = new Abonnement();
        abonnement.setId(12L);
        abonnement.setPlan("annuel");
        abonnement.setReferencePaiement("inv_token_annuel");
        abonnement.setStatut("en_attente");

        when(abonnementRepository.findByReferencePaiement("inv_token_annuel")).thenReturn(Optional.of(abonnement));
        when(paymentService.verifierEtConfirmerPaiement("inv_token_annuel", 15000)).thenReturn(true);

        ResponseEntity<String> response = paymentController.webhook(params, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo("OK");
        assertThat(abonnement.getStatut()).isEqualTo("actif");
        assertThat(abonnement.getDateFin()).isNotNull();
        verify(abonnementRepository).save(abonnement);
    }

    @Test
    @DisplayName("Webhook PayDunya : Notification répétée sur un abonnement déjà actif -> 200 OK et aucune prolongation (Idempotence)")
    void webhook_notificationRepetee_neProlongePasAbonnement() throws Exception {
        String validHash = calculateSha512(MASTER_KEY);
        Map<String, String> params = Map.of(
                "data[token]", "inv_token_actif",
                "data[hash]", validHash
        );

        Abonnement abonnement = new Abonnement();
        abonnement.setId(15L);
        abonnement.setPlan("mensuel");
        abonnement.setReferencePaiement("inv_token_actif");
        abonnement.setStatut("actif");
        java.time.LocalDateTime dateFinInitiale = java.time.LocalDateTime.now().plusDays(20);
        abonnement.setDateFin(dateFinInitiale);

        when(abonnementRepository.findByReferencePaiement("inv_token_actif")).thenReturn(Optional.of(abonnement));

        ResponseEntity<String> response = paymentController.webhook(params, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo("ALREADY_ACTIVE");
        assertThat(abonnement.getDateFin()).isEqualTo(dateFinInitiale);
        verifyNoInteractions(paymentService);
        verify(abonnementRepository, never()).save(any());
    }

    @Test
    @DisplayName("Webhook PayDunya : Le montant attendu est extrait de la colonne montant de la base")
    void webhook_montantExtraitDeLaBase() throws Exception {
        String validHash = calculateSha512(MASTER_KEY);
        Map<String, String> params = Map.of(
                "data[token]", "inv_custom_montant",
                "data[hash]", validHash
        );

        Abonnement abonnement = new Abonnement();
        abonnement.setId(20L);
        abonnement.setPlan("promo_speciale");
        abonnement.setMontant(9900); // Montant spécifique enregistré en base
        abonnement.setReferencePaiement("inv_custom_montant");
        abonnement.setStatut("en_attente");

        when(abonnementRepository.findByReferencePaiement("inv_custom_montant")).thenReturn(Optional.of(abonnement));
        when(paymentService.verifierEtConfirmerPaiement("inv_custom_montant", 9900)).thenReturn(true);

        ResponseEntity<String> response = paymentController.webhook(params, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(paymentService).verifierEtConfirmerPaiement("inv_custom_montant", 9900);
    }

    @Test
    @DisplayName("V4 : une notification rejouée pour un abonnement « expire » ne le réactive pas")
    void webhook_ignoreAbonnementExpire() throws Exception {
        Map<String, String> params = Map.of(
                "data[token]", "inv_expire",
                "data[hash]", calculateSha512(MASTER_KEY)
        );
        Abonnement abonnement = new Abonnement();
        abonnement.setId(77L);
        abonnement.setPlan("mensuel");
        abonnement.setStatut("expire");
        when(abonnementRepository.findByReferencePaiement("inv_expire")).thenReturn(Optional.of(abonnement));

        ResponseEntity<String> response = paymentController.webhook(params, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo("ALREADY_EXPIRED");
        assertThat(abonnement.getStatut()).isEqualTo("expire");
        verifyNoInteractions(paymentService);
        verify(abonnementRepository, never()).save(any());
    }
}
