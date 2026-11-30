package sn.farmerai.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Entity
@Table(name = "ip_usages", uniqueConstraints = {
        @UniqueConstraint(name = "uq_ip_jour", columnNames = {"ipAddress", "dateJour"})
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IpUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 45)
    private String ipAddress;

    @Column(nullable = false)
    private LocalDate dateJour;

    @Column(nullable = false)
    @Builder.Default
    private Integer nombreEssais = 1;
}
