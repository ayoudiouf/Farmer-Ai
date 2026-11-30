package sn.farmerai.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
public class OtpSenderRouter {

    private final Map<OtpSenderService.Canal, OtpSenderService> senders;

    @Value("${app.auth.otp.canal-defaut:SMS}")
    private String canalDefautConfig;

    public OtpSenderRouter(List<OtpSenderService> senderList) {
        this.senders = senderList.stream()
                .collect(Collectors.toMap(OtpSenderService::getCanal, Function.identity()));
    }

    public boolean envoyerOtp(String telephone, String code, String canalDemande) {
        OtpSenderService.Canal canal;
        try {
            canal = (canalDemande != null && !canalDemande.isBlank())
                    ? OtpSenderService.Canal.valueOf(canalDemande.toUpperCase())
                    : OtpSenderService.Canal.valueOf(canalDefautConfig.toUpperCase());
        } catch (IllegalArgumentException e) {
            canal = OtpSenderService.Canal.SMS;
        }

        OtpSenderService sender = senders.get(canal);
        if (sender == null) {
            sender = senders.get(OtpSenderService.Canal.SMS);
        }

        return sender.envoyerOtp(telephone, code);
    }
}
