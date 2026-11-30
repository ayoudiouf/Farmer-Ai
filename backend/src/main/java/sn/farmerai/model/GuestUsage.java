package sn.farmerai.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "guest_usages")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GuestUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String deviceId;

    @Column(nullable = false)
    @Builder.Default
    private Integer nombreDiagnostics = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer nombreQuestions = 0;

    @Column(nullable = false)
    @Builder.Default
    private Integer totalEssais = 0;

    @Builder.Default
    private LocalDateTime premierEssai = LocalDateTime.now();

    @Builder.Default
    private LocalDateTime dernierEssai = LocalDateTime.now();
}
