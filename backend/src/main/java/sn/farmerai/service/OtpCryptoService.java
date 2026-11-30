package sn.farmerai.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

@Service
@Slf4j
public class OtpCryptoService {

    private final String hmacSecret;

    public OtpCryptoService(@Value("${app.jwt.secret:CHANGE_ME_DEV_ONLY_SUPER_SECRET_KEY_MIN_256_BITS}") String secret) {
        this.hmacSecret = secret;
    }

    /**
     * Hache le code OTP combiné au numéro avec HMAC-SHA256.
     */
    public String hashOtp(String telephone, String codeClair) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKey = new SecretKeySpec(hmacSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(secretKey);
            String payload = telephone + ":" + codeClair;
            byte[] rawHmac = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(rawHmac);
        } catch (Exception e) {
            throw new IllegalStateException("Erreur lors du hachage de l'OTP", e);
        }
    }

    /**
     * Vérification en temps constant (Constant-Time) pour prévenir les attaques temporelles (Timing Attacks).
     */
    public boolean verifierOtp(String telephone, String codeSaisi, String codeHashStocke) {
        if (codeSaisi == null || codeHashStocke == null || telephone == null) {
            return false;
        }
        String hachageCandidat = hashOtp(telephone, codeSaisi.trim());
        byte[] a = hachageCandidat.getBytes(StandardCharsets.UTF_8);
        byte[] b = codeHashStocke.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }

    /**
     * Masque un numéro de téléphone pour la journalisation sécurisée (RGPD & Confidentialité).
     * Ex: 771234567 -> 77 *** ** 67
     */
    public static String masquerTelephone(String telephone) {
        if (telephone == null || telephone.length() < 4) {
            return "***";
        }
        String clean = telephone.replaceAll("\\s+", "");
        if (clean.length() <= 6) {
            return clean.substring(0, 2) + "***";
        }
        String debut = clean.substring(0, Math.min(4, clean.length() / 2));
        String fin = clean.substring(clean.length() - 2);
        return debut + " *** ** " + fin;
    }
}
