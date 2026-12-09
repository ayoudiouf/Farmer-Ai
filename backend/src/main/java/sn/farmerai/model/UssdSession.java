package sn.farmerai.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "ussd_sessions")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UssdSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String sessionId;

    @Builder.Default
    @Column(nullable = false, length = 20)
    private String canal = "USSD";

    @Column(name = "user_id")
    private Long userId; // compte rattaché (V4), null pour un invité ou un numéro inconnu

    @Builder.Default
    @Column(nullable = false)
    private LocalDateTime dateSession = LocalDateTime.now();
}
