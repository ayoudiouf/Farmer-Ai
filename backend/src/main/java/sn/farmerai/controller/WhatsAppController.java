package sn.farmerai.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import sn.farmerai.rag.RagConseilService;
import sn.farmerai.service.WhatsAppService;

/**
 * Contrôleur Webhook pour le canal WhatsApp Business.
 * Conforme aux spécifications Meta WhatsApp Cloud API.
 */
@RestController
@RequestMapping("/api/whatsapp")
@RequiredArgsConstructor
@Slf4j
public class WhatsAppController {

    private final WhatsAppService whatsAppService;
    private final RagConseilService ragConseilService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${app.whatsapp.verify-token:farmerai_webhook_secret}")
    private String verifyToken;

    /**
     * Endpoint GET pour la validation du Webhook par Meta lors de la configuration.
     */
    @GetMapping("/webhook")
    public ResponseEntity<String> validerWebhook(
            @RequestParam("hub.mode") String mode,
            @RequestParam("hub.verify_token") String token,
            @RequestParam("hub.challenge") String challenge) {

        log.info("Validation Webhook WhatsApp demandée avec token : {}", token);

        if ("subscribe".equals(mode) && verifyToken.equals(token)) {
            return ResponseEntity.ok(challenge);
        } else {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Token de vérification invalide");
        }
    }

    /**
     * Endpoint POST pour la réception des messages WhatsApp des agriculteurs.
     */
    @PostMapping("/webhook")
    public ResponseEntity<String> recevoirMessage(@RequestBody String payload) {
        log.info("Webhook WhatsApp reçu : {}", payload);

        try {
            JsonNode root = objectMapper.readTree(payload);
            JsonNode entry = root.path("entry");

            if (entry.isArray() && !entry.isEmpty()) {
                JsonNode changes = entry.get(0).path("changes");
                if (changes.isArray() && !changes.isEmpty()) {
                    JsonNode value = changes.get(0).path("value");
                    JsonNode messages = value.path("messages");

                    if (messages.isArray() && !messages.isEmpty()) {
                        JsonNode message = messages.get(0);
                        String expediteur = message.path("from").asText();
                        String typeMessage = message.path("type").asText();

                        if ("text".equals(typeMessage)) {
                            String texteQuestion = message.path("text").path("body").asText();
                            log.info("Question reçue de {} : {}", expediteur, texteQuestion);

                            // Interrogation du moteur RAG pour les conseils agronomiques
                            RagConseilService.ReponseConseil conseil = ragConseilService.repondre(texteQuestion, "français");

                            String messageReponse = "🌱 *FarmerAI Conseil* :\n\n" + conseil.reponse();
                            if (!conseil.sourcesUtilisees().isEmpty()) {
                                messageReponse += "\n\n_Source : " + String.join(", ", conseil.sourcesUtilisees()) + "_";
                            }

                            // Envoi de la réponse à l'agriculteur
                            whatsAppService.envoyerMessageTexte(expediteur, messageReponse);
                        } else if ("image".equals(typeMessage)) {
                            whatsAppService.envoyerMessageTexte(
                                    expediteur,
                                    "📷 Photo reçue ! Pour un diagnostic précis des maladies foliaires, vous pouvez également utiliser notre application web sur https://farmerai.tech."
                            );
                        }
                    }
                }
            }

            return ResponseEntity.ok("EVENT_RECEIVED");
        } catch (Exception e) {
            log.error("Erreur lors du traitement du message WhatsApp : {}", e.getMessage());
            return ResponseEntity.ok("EVENT_PROCESSED_WITH_WARNING");
        }
    }
}
