package sn.farmerai.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import sn.farmerai.repository.PageViewRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TrafficTrackingServiceTest {

    @Mock private PageViewRepository pageViewRepository;
    @Mock private CurrentUserResolver currentUserResolver;

    @InjectMocks
    private TrafficTrackingService trafficTrackingService;

    @Test
    @DisplayName("Visite d'un administrateur : ignorée de manière synchrone avant tout thread async")
    void visiteAdmin_ignoreeSynchrone() {
        when(currentUserResolver.isCurrentUserAdmin()).thenReturn(true);

        trafficTrackingService.enregistrerVue("visitor-123", "/accueil", "192.168.1.1");

        // Aucun enregistrement en base
        verifyNoInteractions(pageViewRepository);
    }

    @Test
    @DisplayName("Nettoyage des paramètres d'URL et des ancres : /accueil?ref=facebook#promo -> /accueil")
    void nettoyageChemin_supprimeParamsEtHash() {
        assertThat(TrafficTrackingService.nettoyerChemin("/accueil?ref=facebook&token=xyz#section"))
                .isEqualTo("/accueil");
        assertThat(TrafficTrackingService.nettoyerChemin("/DIAGNOSTIC/"))
                .isEqualTo("/diagnostic");
    }

    @Test
    @DisplayName("Route non autorisée hors liste blanche : rejetée sans enregistrement")
    void routeHorsListeBlanche_rejetee() {
        when(currentUserResolver.isCurrentUserAdmin()).thenReturn(false);

        trafficTrackingService.enregistrerVue("visitor-123", "/admin/secret", "192.168.1.1");
        trafficTrackingService.enregistrerVue("visitor-123", "/.env", "192.168.1.1");

        verifyNoInteractions(pageViewRepository);
    }

    @Test
    @DisplayName("Route valide enregistrée avec identifiant visiteur et chemin propre")
    void routeValide_enregistree() {
        when(currentUserResolver.isCurrentUserAdmin()).thenReturn(false);

        trafficTrackingService.enregistrerVue("visitor-uuid-456", "/diagnostic?foo=bar", "10.0.0.1");

        verify(pageViewRepository, times(1)).save(argThat(pv ->
                "visitor-uuid-456".equals(pv.getVisitorId()) && "/diagnostic".equals(pv.getPath())
        ));
    }
}
