package sn.farmerai.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import sn.farmerai.config.AdminCacheConfig;
import sn.farmerai.repository.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Cache serveur : deux appels rapprochés pour la même période ne recalculent qu'une fois ;
 * une autre période a sa propre entrée.
 */
@SpringJUnitConfig
@Import({AdminCacheConfig.class, AdminStatsService.class})
class AdminStatsCacheTest {

    @Autowired private AdminStatsService service;
    @MockBean private PageViewRepository pageViewRepository;
    @MockBean private UserRepository userRepository;
    @MockBean private DiagnosticRepository diagnosticRepository;
    @MockBean private ChatLogRepository chatLogRepository;
    @MockBean private UssdSessionRepository ussdSessionRepository;
    @MockBean private AbonnementRepository abonnementRepository;
    @MockBean private RefreshTokenRepository refreshTokenRepository;
    @MockBean private org.springframework.transaction.PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("Cache : 2 appels même période -> 1 calcul ; autre période -> nouveau calcul")
    void cacheCourt() {
        when(abonnementRepository.sumTotalRevenuActif()).thenReturn(0L);
        when(abonnementRepository.sumRevenuDepuis(any())).thenReturn(0L);

        var r1 = service.genererStatistiques(30);
        var r2 = service.genererStatistiques(30);
        assertThat(r2).isSameAs(r1);
        verify(pageViewRepository, times(1)).traficParJour(any());

        service.genererStatistiques(7);
        verify(pageViewRepository, times(2)).traficParJour(any());
    }
}
