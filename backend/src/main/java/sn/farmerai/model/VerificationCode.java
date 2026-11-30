package sn.farmerai.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "verification_codes")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VerificationCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String telephone;

    @Column(nullable = false)
    private String codeHash; // Hashé en BCrypt ou SHA-256

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String canal = "SMS"; // SMS ou WHATSAPP

    @Column(nullable = false)
    private LocalDateTime dateExpiration;

    @Column(nullable = false)
    @Builder.Default
    private Integer tentatives = 0;

    @Column(nullable = false)
    @Builder.Default
    private Boolean consomme = false;

    @Builder.Default
    private LocalDateTime dateCreation = LocalDateTime.now();

    public boolean isExpired() {
        return LocalDateTime.now().isAfter(this.dateExpiration);
    }
}
