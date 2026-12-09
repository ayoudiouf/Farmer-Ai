package sn.farmerai.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import sn.farmerai.model.Abonnement;
import sn.farmerai.repository.AbonnementRepository;

import java.time.LocalDateTime;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private final RestTemplate restTemplate;
    private final AbonnementRepository abonnementRepository;

    @Value("${paydunya.master-key}")
    private String masterKey;
    @Value("${paydunya.private-key}")
    private String privateKey;
    @Value("${paydunya.public-key}")
    private String publicKey;
    @Value("${paydunya.token}")
    private String token;
    @Value("${app.base-url}")
    private String baseUrl;
    @Value("${app.api-base-url:${api.base-url:${app.base-url}}}")
    private String apiBaseUrl;

    private static final String URL_SANDBOX = "https://app.paydunya.com/sandbox-api/v1/checkout-invoice/create";
    private static final String URL_LIVE = "https://app.paydunya.com/api/v1/checkout-invoice/create";
    private static final String URL_CONFIRM_SANDBOX = "https://app.paydunya.com/sandbox-api/v1/checkout-invoice/confirm/";
    private static final String URL_CONFIRM_LIVE = "https://app.paydunya.com/api/v1/checkout-invoice/confirm/";

    public record LienPaiement(String url, String tokenFacture) {}

    public LienPaiement creerAbonnement(String userId, String plan) {
        int montant = plan.equals("annuel") ? 15000 : 1500;

        Map<String, Object> body = Map.of(
                "invoice", Map.of(
                        "total_amount", montant,
                        "description", "Abonnement FarmerAI - " + plan
                ),
                "store", Map.of("name", "FarmerAI"),
                "actions", Map.of(
                        "cancel_url", baseUrl + "/abonnement/annule",
                        "return_url", baseUrl + "/abonnement/succes",
                        "callback_url", apiBaseUrl + "/api/paiements/webhook"
                ),
                "custom_data", Map.of("userId", userId, "plan", plan)
        );

        HttpHeaders headers = new HttpHeaders();
        headers.set("PAYDUNYA-MASTER-KEY", masterKey);
        headers.set("PAYDUNYA-PRIVATE-KEY", privateKey);
        headers.set("PAYDUNYA-PUBLIC-KEY", publicKey);
        headers.set("PAYDUNYA-TOKEN", token);
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> requestEntity = new HttpEntity<>(body, headers);

        // Detection automatique du mode selon le prefixe de la cle privee
        String urlAppel = privateKey.startsWith("test_") ? URL_SANDBOX : URL_LIVE;

        @SuppressWarnings("unchecked")
        Map<String, Object> response = restTemplate.postForObject(urlAppel, requestEntity, Map.class);

        // PayDunya renvoie response_code "00" en cas de succès ; sinon response_text contient le message d'erreur
        if (response == null || !"00".equals(String.valueOf(response.get("response_code")))) {
            log.error("Création de facture PayDunya refusée : {}", response);
            throw new IllegalStateException("PayDunya a refusé la création de la facture");
        }

        String checkoutUrl = (String) response.get("response_text");
        String invoiceToken = (String) response.get("token");

        Abonnement abonnement = new Abonnement();
        abonnement.setUserId(userId);
        abonnement.setPlan(plan);
        abonnement.setMontant(montant);
        abonnement.setStatut("en_attente");
        abonnement.setDateDebut(LocalDateTime.now());
        abonnement.setReferencePaiement(invoiceToken);
        abonnementRepository.save(abonnement);

        return new LienPaiement(checkoutUrl, invoiceToken);
    }

    /**
     * Confirme l'authenticité et le montant d'une facture PayDunya via l'API officielle
     * GET /api/v1/checkout-invoice/confirm/{tokenFacture}.
     */
    public boolean verifierEtConfirmerPaiement(String tokenFacture, int montantAttendu) {
        String urlConfirm = (privateKey != null && privateKey.startsWith("test_"))
                ? URL_CONFIRM_SANDBOX + tokenFacture
                : URL_CONFIRM_LIVE + tokenFacture;

        HttpHeaders headers = new HttpHeaders();
        headers.set("PAYDUNYA-MASTER-KEY", masterKey);
        headers.set("PAYDUNYA-PRIVATE-KEY", privateKey);
        headers.set("PAYDUNYA-PUBLIC-KEY", publicKey);
        headers.set("PAYDUNYA-TOKEN", token);

        HttpEntity<?> requestEntity = new HttpEntity<>(headers);
        try {
            @SuppressWarnings("unchecked")
            ResponseEntity<Map> response = restTemplate.exchange(urlConfirm, HttpMethod.GET, requestEntity, Map.class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                Map body = response.getBody();
                String status = (String) body.get("status");
                @SuppressWarnings("unchecked")
                Map<String, Object> invoice = (Map<String, Object>) body.get("invoice");
                Number totalAmount = invoice != null ? (Number) invoice.get("total_amount") : null;

                if ("completed".equalsIgnoreCase(status) && totalAmount != null && totalAmount.intValue() == montantAttendu) {
                    log.info("Paiement PayDunya validé par API pour le token {} (Montant vérifié : {} FCFA)", tokenFacture, totalAmount);
                    return true;
                } else {
                    log.warn("Paiement PayDunya refusé par vérification API : status={}, montantReçu={}, montantAttendu={}",
                            status, totalAmount, montantAttendu);
                }
            }
        } catch (Exception e) {
            log.error("Erreur lors de l'appel à checkout-invoice/confirm pour token {} : {}", tokenFacture, e.getMessage());
        }
        return false;
    }
}