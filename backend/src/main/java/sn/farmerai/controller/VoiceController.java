package sn.farmerai.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import lombok.RequiredArgsConstructor;
import sn.farmerai.model.User;
import sn.farmerai.service.CurrentUserResolver;
import sn.farmerai.service.OtpCryptoService;

@RestController
@RequestMapping("/api/voix")
@RequiredArgsConstructor
public class VoiceController {

    @Value("${africastalking.username}")
    private String username;

    @Value("${africastalking.api-key}")
    private String apiKey;

    @Value("${africastalking.caller-id}")
    private String callerId;

    private final CurrentUserResolver currentUserResolver;
    private final RestTemplate restTemplate = new RestTemplate();

    @PostMapping("/appeler")
    public ResponseEntity<?> appelerAgriculteur() {
        User user = currentUserResolver.resolveCurrentUser()
                .orElseThrow(() -> new SecurityException("Utilisateur non authentifié"));

        String numero = user.getTelephone();
        if (numero == null || numero.isBlank()) {
            return ResponseEntity.badRequest().body(
                    new ErreurDiagnostic("NUMERO_MANQUANT", "Aucun numéro de téléphone rattaché à votre compte.")
            );
        }

        // Format international pour Africa's Talking (+221...)
        String to = numero.startsWith("+") ? numero : ("+221" + sn.farmerai.service.PhoneNumberNormalizer.normalize(numero));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.set("Accept", "application/json");
        headers.set("apiKey", apiKey);

        MultiValueMap<String, String> corps = new LinkedMultiValueMap<>();
        corps.add("username", username);
        corps.add("to", to);
        corps.add("from", callerId);

        HttpEntity<MultiValueMap<String, String>> requete = new HttpEntity<>(corps, headers);

        try {
            ResponseEntity<String> reponse = restTemplate.postForEntity(
                "https://voice.africastalking.com/call", requete, String.class);
            return ResponseEntity.ok(reponse.getBody());
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(new ErreurDiagnostic("APPEL_ECHEC", "Impossible de lancer l'appel : " + e.getMessage()));
        }
    }
}