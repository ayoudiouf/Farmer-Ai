package sn.farmerai.service;

public interface OtpSenderService {
    enum Canal { SMS, WHATSAPP }

    boolean envoyerOtp(String telephoneNormalise, String code);

    Canal getCanal();
}
