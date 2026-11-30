package sn.farmerai.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;

@Service
@Slf4j
public class SmsOtpSenderServiceImpl implements OtpSenderService {

    private final SmsService smsService;
    private final Environment environment;
    private final RestTemplate restTemplate;

    @Value("${africastalking.username:}")
    private String atUsername;

    @Value("${africastalking.api-key:}")
    private String atApiKey;

    @Value("${africastalking.caller-id:}")
    private String atCallerId;

    public SmsOtpSenderServiceImpl(SmsService smsService, Environment environment) {
        this.smsService = smsService;
        this.environment = environment;
        this.restTemplate = new RestTemplate();
    }

    @Override
    public boolean envoyerOtp(String telephoneNormalise, String code) {
        String numMasque = OtpCryptoService.masquerTelephone(telephoneNormalise);
        log.info("Envoi d'un code OTP par SMS vers {}", numMasque);

        String message = "FarmerAI : Votre code de connexion est " + code + ". Valable 5 minutes. Ne le partagez jamais.";

        // 1. Envoi via Africa's Talking si configuré
        if (atApiKey != null && !atApiKey.isBlank()) {
            try {
                return envoyerViaAfricasTalking(telephoneNormalise, message);
            } catch (Exception e) {
                log.error("Échec envoi Africa's Talking vers {} : {}", numMasque, e.getMessage());
            }
        }

        // 2. Fallback Orange SMS si configuré
        try {
            smsService.sendSms(telephoneNormalise, message);
            return true;
        } catch (Exception e) {
            log.warn("Orange SMS non disponible : {}", e.getMessage());
        }

        // 3. Mode développement local : affichage dans la console pour permettre le test immédiat
        boolean isProd = Arrays.asList(environment.getActiveProfiles()).contains("prod");
        if (!isProd) {
            log.info("════════════════════════════════════════════════════════════════");
            log.info("📢 [DEV LOCAL] Code OTP pour {} : {}", telephoneNormalise, code);
            log.info("════════════════════════════════════════════════════════════════");
            return true;
        }

        log.error("SÉCURITÉ : Aucun fournisseur SMS disponible en production pour {}", numMasque);
        return false;
    }

    private boolean envoyerViaAfricasTalking(String telephone, String message) {
        String url = "https://api.africastalking.com/version1/messaging";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.set("apiKey", atApiKey);
        headers.set("Accept", "application/json");

        String formattedPhone = telephone.startsWith("+")
                ? telephone
                : ("+221" + telephone.replaceAll("^(00221|\\+221)", "").trim());

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("username", (atUsername != null && !atUsername.isBlank()) ? atUsername : "sandbox");
        body.add("to", formattedPhone);
        body.add("message", message);
        if (atCallerId != null && !atCallerId.isBlank()) {
            body.add("from", atCallerId);
        }

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);
        restTemplate.postForEntity(url, request, String.class);
        return true;
    }

    @Override
    public Canal getCanal() {
        return Canal.SMS;
    }
}
