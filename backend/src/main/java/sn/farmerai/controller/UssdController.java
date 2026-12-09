package sn.farmerai.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import sn.farmerai.model.ChatLog;
import sn.farmerai.model.UssdSession;
import sn.farmerai.rag.RagConseilService;
import sn.farmerai.repository.ChatLogRepository;
import sn.farmerai.repository.UssdSessionRepository;
import sn.farmerai.service.CurrentUserResolver;

/**
 * Webhook USSD Africa's Talking (*123#).
 * URL à configurer chez Africa's Talking : https://api.farmerai.tech/api/ussd/callback?secret=<VOTRE_SECRET>
 */
@RestController
@RequestMapping("/api/ussd")
@RequiredArgsConstructor
@Slf4j
public class UssdController {

    private final RagConseilService ragConseilService;
    private final UssdSessionRepository ussdSessionRepository;
    private final ChatLogRepository chatLogRepository;
    private final CurrentUserResolver currentUserResolver;

    @Value("${app.ussd.webhook-secret:}")
    private String configuredSecret;

    @PostMapping(value = "/callback", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> callback(
            @RequestParam("sessionId") String sessionId,
            @RequestParam("phoneNumber") String phoneNumber,
            @RequestParam(value = "text", defaultValue = "") String text,
            @RequestParam(value = "secret", required = false) String requestSecret,
            @RequestHeader(value = "X-Webhook-Secret", required = false) String headerSecret) {

        // 1. Contrôle strict de configuration du secret USSD
        if (configuredSecret == null || configuredSecret.isBlank()) {
            log.warn("Appel USSD refusé : la variable d'environnement USSD_WEBHOOK_SECRET n'est pas configurée.");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body("END Service USSD temporairement indisponible.");
        }

        // 2. Vérification d'authenticité de l'appelant (secret masqué dans les logs)
        String candidateSecret = requestSecret != null ? requestSecret : headerSecret;
        if (!configuredSecret.equals(candidateSecret)) {
            log.warn("Appel USSD non autorisé : secret absent ou invalide.");
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("END Accès non autorisé.");
        }

        // 3. Déduplication de la session : comptabilisée une seule fois quel que soit le nombre d'étapes
        // Zéro stockage de numéro de téléphone (respect absolu de la vie privée) : seul l'identifiant
        // du compte FarmerAI correspondant est rattaché, s'il existe.
        Long userId = resoudreCompte(phoneNumber);
        if (sessionId != null && !sessionId.isBlank()) {
            try {
                if (!ussdSessionRepository.existsBySessionId(sessionId)) {
                    ussdSessionRepository.save(UssdSession.builder()
                            .sessionId(sessionId)
                            .canal("USSD")
                            .userId(userId)
                            .build());
                }
            } catch (Exception ignored) {
                // Ignore les doublons concurrents garantis par la contrainte UNIQUE(session_id)
            }
        }

        String[] etapes = text.isEmpty() ? new String[0] : text.split("\\*");

        // Étape 0 : menu principal
        if (etapes.length == 0) {
            return ResponseEntity.ok("CON Bienvenue sur FarmerAI\n"
                 + "1. Conseil sur une culture\n"
                 + "2. Alerte météo\n"
                 + "3. Parler à un conseiller");
        }

        // Étape 1 : choix "Conseil sur une culture" -> demander la culture
        if (etapes.length == 1 && etapes[0].equals("1")) {
            return ResponseEntity.ok("CON Quelle culture ? (ex: mil, arachide, tomate)");
        }

        // Étape 2 : culture saisie -> répondre avec le RAG
        if (etapes.length == 2 && etapes[0].equals("1")) {
            String culture = etapes[1];
            var reponse = ragConseilService.repondre("Conseil général pour la culture : " + culture, "français");

            // Journalisation de la question par canal sans stocker le texte
            try {
                chatLogRepository.save(ChatLog.builder().canal("USSD").langue("français").userId(userId).build());
            } catch (Exception ignored) {}

            String texteCourt = reponse.reponse().length() > 300
                    ? reponse.reponse().substring(0, 300) + "..."
                    : reponse.reponse();
            return ResponseEntity.ok("END " + texteCourt);
        }

        // Étape 1 : météo
        if (etapes.length == 1 && etapes[0].equals("2")) {
            return ResponseEntity.ok("END Les alertes météo localisées seront bientôt disponibles pour votre région.");
        }

        // Étape 1 : conseiller humain
        if (etapes.length == 1 && etapes[0].equals("3")) {
            return ResponseEntity.ok("END Un conseiller vous contactera prochainement.");
        }

        return ResponseEntity.ok("END Option invalide. Merci de recommencer.");
    }

    private Long resoudreCompte(String phoneNumber) {
        try {
            return currentUserResolver.findByIdentifier(phoneNumber).map(u -> u.getId()).orElse(null);
        } catch (Exception e) {
            return null;
        }
    }
}
