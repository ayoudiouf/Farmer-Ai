package sn.farmerai.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class TurnstileVerificationService {

    private final RestTemplate restTemplate;

    @Value("${app.auth.turnstile.secret-key:}")
    private String turnstileSecretKey;

    @Value("${app.auth.turnstile.enabled:false}")
    private boolean turnstileEnabled;

    private static final String TURNSTILE_VERIFY_URL = "https://challenges.cloudflare.com/turnstile/v0/siteverify";

    public boolean validerToken(String turnstileToken, String clientIp) {
        if (!turnstileEnabled) {
            log.debug("Turnstile désactivé (mode dev/test). Token accepté.");
            return true;
        }

        if (turnstileToken == null || turnstileToken.isBlank()) {
            log.warn("Tentative d'envoi OTP sans jeton Turnstile.");
            return false;
        }

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

            MultiValueMap<String, String> map = new LinkedMultiValueMap<>();
            map.add("secret", turnstileSecretKey);
            map.add("response", turnstileToken);
            if (clientIp != null && !clientIp.isBlank()) {
                map.add("remoteip", clientIp);
            }

            HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(map, headers);
            @SuppressWarnings("unchecked")
            Map<String, Object> response = restTemplate.postForObject(TURNSTILE_VERIFY_URL, request, Map.class);

            if (response != null && Boolean.TRUE.equals(response.get("success"))) {
                return true;
            } else {
                log.warn("Échec validation Turnstile pour IP {} : {}", clientIp, response);
                return false;
            }
        } catch (Exception e) {
            log.error("Erreur communication Cloudflare Turnstile : {}", e.getMessage());
            return false;
        }
    }
}
