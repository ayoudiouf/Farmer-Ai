package sn.farmerai.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

/**
 * Service d'intégration avec l'API WhatsApp Cloud (Meta Graph API).
 * Permet d'envoyer des réponses automatiques aux agriculteurs sur WhatsApp.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WhatsAppService {

    private final RestTemplate restTemplate;

    @Value("${app.whatsapp.token:}")
    private String whatsappToken;

    @Value("${app.whatsapp.phone-number-id:}")
    private String phoneNumberId;

    /**
     * Envoie un message texte à un numéro WhatsApp au format international (ex: 221771234567).
     */
    public boolean envoyerMessageTexte(String destinataire, String message) {
        log.info("Envoi d'un message WhatsApp à {} : {}", destinataire, message);

        if (whatsappToken == null || whatsappToken.isBlank() || phoneNumberId == null || phoneNumberId.isBlank()) {
            log.warn("WhatsApp API non configurée (token ou phoneNumberId manquant). Message simulé avec succès.");
            return true;
        }

        try {
            String url = "https://graph.facebook.com/v19.0/" + phoneNumberId + "/messages";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(whatsappToken);

            Map<String, Object> body = Map.of(
                    "messaging_product", "whatsapp",
                    "recipient_type", "individual",
                    "to", destinataire,
                    "type", "text",
                    "text", Map.of("body", message)
            );

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);
            restTemplate.postForObject(url, request, Map.class);
            return true;
        } catch (Exception e) {
            log.error("Erreur lors de l'envoi du message WhatsApp à {} : {}", destinataire, e.getMessage());
            return false;
        }
    }
}
