package sn.farmerai.dto;

import jakarta.validation.constraints.NotBlank;

public class AuthDtos {

    // Nouveaux DTOs pour auth moderne (sans mot de passe)
    public record DemandeOtpRequest(
            @NotBlank String telephone,
            String canal, // 'SMS' ou 'WHATSAPP'
            String turnstileToken
    ) {}

    public record VerifierOtpRequest(
            @NotBlank String telephone,
            @NotBlank String code,
            String guestDeviceId
    ) {}

    public record GoogleAuthRequest(
            @NotBlank String idToken,
            String guestDeviceId,
            String telephoneAssocie
    ) {}

    public record OnboardingRequest(
            String nomComplet,
            String region,
            String culturePrincipale
    ) {}

    public record AuthSessionResponse(
            Long id,
            String token, // Access Token court (15 min)
            String telephone,
            String email,
            String nomComplet,
            String culturePrincipale,
            String region,
            String role,
            boolean onboardingComplete
    ) {}

    public record UserSummaryDto(
            Long id,
            String telephone,
            String email,
            String nomComplet,
            String culturePrincipale,
            String region,
            String role,
            boolean onboardingComplete
    ) {}


    // DTOs conservés pour compatibilité
    public record RegisterRequest(
            @NotBlank String telephone,
            @NotBlank String nomComplet,
            @NotBlank String motDePasse,
            String region,
            String langue
    ) {}

    public record LoginRequest(
            @NotBlank String telephone,
            @NotBlank String motDePasse
    ) {}

    public record AuthResponse(
            Long id,
            String token,
            String telephone,
            String nomComplet
    ) {}

    public record ForgotPasswordRequest(
            @NotBlank String telephone
    ) {}
}
