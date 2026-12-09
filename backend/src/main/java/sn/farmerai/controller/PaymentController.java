package sn.farmerai.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import sn.farmerai.model.Abonnement;
import sn.farmerai.model.User;
import sn.farmerai.repository.AbonnementRepository;
import sn.farmerai.service.CurrentUserResolver;
import sn.farmerai.service.PaymentService;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/paiements")
@RequiredArgsConstructor
@Slf4j
public class PaymentController {

    private final PaymentService paymentService;
    private final AbonnementRepository abonnementRepository;
    private final CurrentUserResolver currentUserResolver;

    @Value("${paydunya.master-key:}")
    private String configuredMasterKey;

    public record DemandeAbonnement(String plan) {}

    @PostMapping("/abonner")
    public PaymentService.LienPaiement abonner(@RequestBody DemandeAbonnement demande) {
        User user = currentUserResolver.resolveCurrentUser()
                .orElseThrow(() -> new SecurityException("Utilisateur non authentifié"));

        return paymentService.creerAbonnement(user.getId().toString(), demande.plan());
    }

    /**
     * Webhook IPN PayDunya :
     * 1. Vérification cryptographique : data[hash] == SHA-512(PAYDUNYA_MASTER_KEY).
     * 2. Double confirmation via API PayDunya checkout-invoice/confirm/{token} et contrôle du montant exact.
     */
    @PostMapping("/webhook")
    public ResponseEntity<String> webhook(
            @RequestParam(required = false) Map<String, String> params,
            @RequestBody(required = false) Map<String, Object> jsonBody) {

        String candidateHash = extraireParametre("hash", params, jsonBody);
        String invoiceToken = extraireParametre("token", params, jsonBody);
        String status = extraireParametre("status", params, jsonBody);

        log.info("Webhook IPN PayDunya reçu pour token : {}", invoiceToken);

        // 1. Validation du hash SHA-512 de la clé principale
        if (configuredMasterKey != null && !configuredMasterKey.isBlank()) {
            String expectedHash = sha512Hex(configuredMasterKey);
            if (candidateHash == null || !MessageDigest.isEqual(
                    expectedHash.getBytes(StandardCharsets.UTF_8),
                    candidateHash.getBytes(StandardCharsets.UTF_8))) {
                log.warn("Webhook PayDunya rejeté : hash SHA-512 invalide ou manquant.");
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body("INVALID_HASH");
            }
        }

        if (invoiceToken == null || invoiceToken.isBlank()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("MISSING_TOKEN");
        }

        Optional<Abonnement> optAbonnement = abonnementRepository.findByReferencePaiement(invoiceToken);
        if (optAbonnement.isEmpty()) {
            log.warn("Webhook PayDunya : aucun abonnement trouvé pour la référence {}", invoiceToken);
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("NOT_FOUND");
        }

        Abonnement abonnement = optAbonnement.get();

        // 2. Protection contre les notifications répétées (idempotence stricte) :
        // Une notification répétée ne prolonge ni ne réactive un abonnement déjà actif
        if ("actif".equalsIgnoreCase(abonnement.getStatut())) {
            log.info("Notification PayDunya répétée pour l'abonnement #{} déjà actif. Traitement ignoré.", abonnement.getId());
            return ResponseEntity.ok("ALREADY_ACTIVE");
        }

        // Un abonnement passé à « expire » par la tâche planifiée a déjà été payé et consommé :
        // un rejeu de la notification ne doit pas le réactiver gratuitement.
        // (Un paiement « echoue » reste activable : PayDunya peut confirmer un paiement tardif.)
        if ("expire".equalsIgnoreCase(abonnement.getStatut())) {
            log.info("Notification PayDunya pour l'abonnement #{} déjà expiré. Traitement ignoré.", abonnement.getId());
            return ResponseEntity.ok("ALREADY_EXPIRED");
        }

        // 3. Le montant attendu provient de la base de données (enregistré à la création)
        int montantAttendu = abonnement.getMontant() != null
                ? abonnement.getMontant()
                : ("annuel".equalsIgnoreCase(abonnement.getPlan()) ? 15000 : 1500);

        // 4. Double vérification par l'API officielle checkout-invoice/confirm
        boolean confirme = paymentService.verifierEtConfirmerPaiement(invoiceToken, montantAttendu);
        if (!confirme) {
            log.error("Tentative de fraude ou échec de validation PayDunya pour token {}", invoiceToken);
            return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED).body("CONFIRMATION_FAILED");
        }

        abonnement.setStatut("actif");
        int dureeJours = "annuel".equalsIgnoreCase(abonnement.getPlan()) ? 365 : 30;
        abonnement.setDateFin(LocalDateTime.now().plusDays(dureeJours));
        abonnementRepository.save(abonnement);

        log.info("Abonnement activé avec succès pour l'utilisateur {} (Plan : {})", abonnement.getUserId(), abonnement.getPlan());
        return ResponseEntity.ok("OK");
    }

    private String extraireParametre(String cle, Map<String, String> params, Map<String, Object> jsonBody) {
        if (params != null) {
            // PayDunya IPN form-urlencoded : data[hash], data[token], data[status]
            String direct = params.get("data[" + cle + "]");
            if (direct != null && !direct.isBlank()) return direct;

            String simple = params.get(cle);
            if (simple != null && !simple.isBlank()) return simple;
        }

        if (jsonBody != null) {
            // PayDunya JSON : { "data": { "hash": "...", "token": "..." } }
            Object dataObj = jsonBody.get("data");
            if (dataObj instanceof Map<?, ?> dataMap) {
                Object val = dataMap.get(cle);
                if (val != null) return val.toString();
            }
            Object directJson = jsonBody.get(cle);
            if (directJson != null) return directJson.toString();
        }

        return null;
    }

    private static String sha512Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-512");
            byte[] bytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algorithme SHA-512 non disponible", e);
        }
    }
}