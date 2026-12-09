package sn.farmerai.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;
import sn.farmerai.model.Abonnement;
import sn.farmerai.repository.AbonnementRepository;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock private RestTemplate restTemplate;
    @Mock private AbonnementRepository abonnementRepository;

    @InjectMocks
    private PaymentService paymentService;

    private static final String URL_SANDBOX = "https://app.paydunya.com/sandbox-api/v1/checkout-invoice/create";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(paymentService, "masterKey", "master");
        ReflectionTestUtils.setField(paymentService, "privateKey", "test_private");
        ReflectionTestUtils.setField(paymentService, "publicKey", "test_public");
        ReflectionTestUtils.setField(paymentService, "token", "tok");
        ReflectionTestUtils.setField(paymentService, "baseUrl", "https://farmer.example");
        ReflectionTestUtils.setField(paymentService, "apiBaseUrl", "https://api.farmer.example");
    }

    @Test
    @SuppressWarnings("unchecked")
    void creerAbonnement_sandboxOk_retourneUrlEtEnregistreAbonnementEnAttente() {
        when(restTemplate.postForObject(eq(URL_SANDBOX), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(Map.of(
                        "response_code", "00",
                        "response_text", "https://paydunya.com/sandbox-checkout/invoice/abc",
                        "token", "abc"));

        PaymentService.LienPaiement lien = paymentService.creerAbonnement("42", "mensuel");

        assertThat(lien.url()).isEqualTo("https://paydunya.com/sandbox-checkout/invoice/abc");
        assertThat(lien.tokenFacture()).isEqualTo("abc");

        ArgumentCaptor<HttpEntity> requete = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).postForObject(eq(URL_SANDBOX), requete.capture(), eq(Map.class));
        Map<String, Object> body = (Map<String, Object>) requete.getValue().getBody();
        Map<String, Object> actions = (Map<String, Object>) body.get("actions");
        assertThat(actions.get("return_url")).isEqualTo("https://farmer.example/abonnement/succes");
        assertThat(actions.get("cancel_url")).isEqualTo("https://farmer.example/abonnement/annule");
        assertThat(actions.get("callback_url")).isEqualTo("https://api.farmer.example/api/paiements/webhook");

        ArgumentCaptor<Abonnement> abonnement = ArgumentCaptor.forClass(Abonnement.class);
        verify(abonnementRepository).save(abonnement.capture());
        assertThat(abonnement.getValue().getStatut()).isEqualTo("en_attente");
        assertThat(abonnement.getValue().getMontant()).isEqualTo(1500);
        assertThat(abonnement.getValue().getReferencePaiement()).isEqualTo("abc");
    }

    @Test
    void creerAbonnement_refusParPayDunya_leveExceptionSansEnregistrer() {
        when(restTemplate.postForObject(eq(URL_SANDBOX), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(Map.of(
                        "response_code", "1001",
                        "response_text", "Invalid Masterkey Specified"));

        assertThatThrownBy(() -> paymentService.creerAbonnement("42", "annuel"))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(abonnementRepository);
    }
}
