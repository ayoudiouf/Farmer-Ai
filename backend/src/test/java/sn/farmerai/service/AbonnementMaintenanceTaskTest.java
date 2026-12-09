package sn.farmerai.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import sn.farmerai.repository.AbonnementRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AbonnementMaintenanceTaskTest {

    @Test
    @DisplayName("Maintenance : expire à l'instant présent, échec des paiements en attente depuis plus de 24 h")
    void executer_bornesCorrectes() {
        AbonnementRepository repo = mock(AbonnementRepository.class);
        Clock clock = Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), ZoneId.of("UTC"));
        LocalDateTime maintenant = LocalDateTime.of(2026, 12, 9, 10, 0);
        when(repo.expirerAbonnementsEchus(maintenant)).thenReturn(2);
        when(repo.marquerPaiementsEchoues(maintenant.minusHours(24))).thenReturn(1);

        AbonnementMaintenanceTask task = new AbonnementMaintenanceTask(repo, clock);
        AbonnementMaintenanceTask.Resultat r = task.executer();

        assertThat(r.abonnementsExpires()).isEqualTo(2);
        assertThat(r.paiementsEchoues()).isEqualTo(1);
        verify(repo).expirerAbonnementsEchus(maintenant);
        verify(repo).marquerPaiementsEchoues(maintenant.minusHours(24));
    }
}
