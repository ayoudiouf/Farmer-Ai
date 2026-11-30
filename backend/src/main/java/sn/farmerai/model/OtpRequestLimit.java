package sn.farmerai.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "otp_request_limits")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OtpRequestLimit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String identifiant; // numéro ou IP

    @Column(nullable = false, length = 20)
    private String typeIdentifiant; // 'PHONE' ou 'IP'

    @Column(nullable = false)
    private LocalDateTime fenetreTemps;

    @Column(nullable = false)
    @Builder.Default
    private Integer compteur = 1;
}
