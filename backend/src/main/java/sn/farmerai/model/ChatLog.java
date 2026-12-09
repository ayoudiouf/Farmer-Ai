package sn.farmerai.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "chat_logs")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String canal; // WEB, USSD, WHATSAPP

    @Column(length = 30)
    private String langue;

    @Column(name = "user_id")
    private Long userId; // compte rattaché (V4), null pour un invité ou un numéro inconnu

    @Builder.Default
    @Column(nullable = false)
    private LocalDateTime dateQuestion = LocalDateTime.now();
}
