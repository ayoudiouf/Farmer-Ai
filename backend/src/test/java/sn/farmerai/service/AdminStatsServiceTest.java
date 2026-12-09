package sn.farmerai.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import sn.farmerai.config.AdminCacheConfig;
import sn.farmerai.dto.AdminStatsDto.DailyStatItem;
import sn.farmerai.repository.*;

import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminStatsServiceTest {

    @Mock private PageViewRepository pageViewRepository;
    @Mock private UserRepository userRepository;
    @Mock private DiagnosticRepository diagnosticRepository;
    @Mock private ChatLogRepository chatLogRepository;
    @Mock private UssdSessionRepository ussdSessionRepository;
    @Mock private AbonnementRepository abonnementRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;

    @InjectMocks private AdminStatsService service;

    private static List<Object[]> lignes(Object[]... l) {
        return new ArrayList<>(List.of(l));
    }

    @Test
    @DisplayName("Séries 90 jours : 3 requêtes GROUP BY au total, une entrée par jour, zéros pour les jours vides")
    void series90Jours_troisRequetesEtZeros() {
        LocalDate aujourdhui = LocalDate.now();
        LocalDate ilYa3Jours = aujourdhui.minusDays(3);

        when(pageViewRepository.traficParJour(any())).thenReturn(lignes(
                new Object[]{Date.valueOf(aujourdhui), 4L, 11L},
                new Object[]{ilYa3Jours, 2L, 5L}));                       // LocalDate accepté aussi
        when(userRepository.inscriptionsParJour(any())).thenReturn(lignes(
                new Object[]{Date.valueOf(ilYa3Jours), 1L}));
        when(diagnosticRepository.diagnosticsParJour(any())).thenReturn(lignes(
                new Object[]{Date.valueOf(aujourdhui), 3}));             // Integer converti

        List<DailyStatItem> series = service.construireSeriesParJour(90);

        assertThat(series).hasSize(90);
        assertThat(series.get(0).date()).isEqualTo(aujourdhui.minusDays(89));
        assertThat(series.get(89).date()).isEqualTo(aujourdhui);

        DailyStatItem dernier = series.get(89);
        assertThat(dernier.visiteurs()).isEqualTo(4);
        assertThat(dernier.pagesVues()).isEqualTo(11);
        assertThat(dernier.inscriptions()).isZero();
        assertThat(dernier.diagnostics()).isEqualTo(3);

        DailyStatItem j3 = series.get(86);
        assertThat(j3.date()).isEqualTo(ilYa3Jours);
        assertThat(j3.visiteurs()).isEqualTo(2);
        assertThat(j3.inscriptions()).isEqualTo(1);

        assertThat(series.get(10)).isEqualTo(new DailyStatItem(series.get(10).date(), 0, 0, 0, 0));

        // Une seule requête par métrique, quel que soit le nombre de jours
        verify(pageViewRepository, times(1)).traficParJour(any());
        verify(userRepository, times(1)).inscriptionsParJour(any());
        verify(diagnosticRepository, times(1)).diagnosticsParJour(any());
        verify(pageViewRepository, never()).countVisiteursUniquesDepuis(any());
        verify(userRepository, never()).countByDateCreationAfter(any());
        verify(diagnosticRepository, never()).countByDateAnalyseAfter(any());
    }

    @Test
    @DisplayName("Séries : la borne basse est le début du premier jour de la période")
    void series_borneBasse() {
        org.mockito.ArgumentCaptor<LocalDateTime> debut = org.mockito.ArgumentCaptor.forClass(LocalDateTime.class);
        service.construireSeriesParJour(7);
        verify(pageViewRepository).traficParJour(debut.capture());
        assertThat(debut.getValue()).isEqualTo(LocalDate.now().minusDays(6).atStartOfDay());
    }
}
