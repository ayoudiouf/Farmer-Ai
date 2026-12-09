package sn.farmerai.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "users")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String photoUrl;

    @Column(unique = true)
    private String telephone; // numéro utilisé pour WhatsApp/USSD / OTP

    @Column(unique = true)
    private String email;

    @Column(unique = true)
    private String googleId;

    private String nomComplet;

    private String region; // pour conseils agronomiques localisés

    private String culturePrincipale; // renseigné lors de l'onboarding rapide

    @Enumerated(EnumType.STRING)
    private LangueLocale langue; // FRANCAIS, WOLOF, DIOLA, SERERE

    @com.fasterxml.jackson.annotation.JsonIgnore
    private String motDePasseHash; // optionnel (auth sans mot de passe OTP / Google)

    @Enumerated(EnumType.STRING)
    private Role role; // AGRICULTEUR, COOPERATIVE, ADMIN

    @Builder.Default
    private LocalDateTime dateCreation = LocalDateTime.now();

    private LocalDateTime derniereConnexion; // mise à jour à l'ouverture et au rafraîchissement de session (V4)

    public enum LangueLocale { FRANCAIS, WOLOF, DIOLA, SERERE }
    public enum Role { AGRICULTEUR, COOPERATIVE, ADMIN }
}
