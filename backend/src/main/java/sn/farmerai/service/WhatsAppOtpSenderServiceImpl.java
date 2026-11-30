package sn.farmerai.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class WhatsAppOtpSenderServiceImpl implements OtpSenderService {

    private final WhatsAppService whatsAppService;

    @Override
    public boolean envoyerOtp(String telephoneNormalise, String code) {
        String numMasque = OtpCryptoService.masquerTelephone(telephoneNormalise);
        log.info("Envoi d'un code OTP par WhatsApp vers {}", numMasque);

        // Format international pour WhatsApp (ex: 221771234567)
        String destinataire = telephoneNormalise.startsWith("+")
                ? telephoneNormalise.substring(1)
                : (telephoneNormalise.startsWith("221") ? telephoneNormalise : "221" + telephoneNormalise);

        String message = "🌱 *FarmerAI* : Votre code de vérification est *" + code + "* (valable 5 minutes).";
        try {
            return whatsAppService.envoyerMessageTexte(destinataire, message);
        } catch (Exception e) {
            log.error("Échec envoi WhatsApp vers {} : {}", numMasque, e.getMessage());
            return false;
        }
    }

    @Override
    public Canal getCanal() {
        return Canal.WHATSAPP;
    }
}
