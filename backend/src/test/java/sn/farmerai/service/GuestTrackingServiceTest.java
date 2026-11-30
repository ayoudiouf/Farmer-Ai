package sn.farmerai.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import sn.farmerai.model.Diagnostic;
import sn.farmerai.model.GuestUsage;
import sn.farmerai.model.IpUsage;
import sn.farmerai.model.User;
import sn.farmerai.repository.DiagnosticRepository;
import sn.farmerai.repository.GuestUsageRepository;
import sn.farmerai.repository.IpUsageRepository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GuestTrackingServiceTest {

    @Mock
    private GuestUsageRepository guestUsageRepository;

    @Mock
    private IpUsageRepository ipUsageRepository;

    @Mock
    private DiagnosticRepository diagnosticRepository;

    @InjectMocks
    private GuestTrackingService guestTrackingService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(guestTrackingService, "maxTotalEssais", 3);
        ReflectionTestUtils.setField(guestTrackingService, "maxDiagnostics", 2);
        ReflectionTestUtils.setField(guestTrackingService, "maxEssaisIpJour", 15);
    }

    @Test
    @DisplayName("Nouvel invité : premier diagnostic autorisé avec 3 essais restants")
    void testPremierEssaiAutorise() {
        when(ipUsageRepository.findByIpAddressAndDateJour(eq("192.168.1.1"), any(LocalDate.class)))
                .thenReturn(Optional.empty());
        when(guestUsageRepository.findByDeviceId("dev-123"))
                .thenReturn(Optional.empty());

        var status = guestTrackingService.verifierQuota("dev-123", "192.168.1.1", GuestTrackingService.TypeEssai.DIAGNOSTIC_PHOTO);

        assertTrue(status.autorise());
        assertEquals(3, status.essaisRestants());
        assertEquals(0, status.diagnosticsEffectues());
    }

    @Test
    @DisplayName("Plafond diagnostics photo atteint : 2 diagnostics déjà effectués, le 3e est refusé")
    void testPlafondDiagnosticsAtteint() {
        when(ipUsageRepository.findByIpAddressAndDateJour(eq("192.168.1.1"), any(LocalDate.class)))
                .thenReturn(Optional.empty());

        GuestUsage usage = GuestUsage.builder()
                .deviceId("dev-123")
                .nombreDiagnostics(2)
                .nombreQuestions(0)
                .totalEssais(2)
                .build();
        when(guestUsageRepository.findByDeviceId("dev-123"))
                .thenReturn(Optional.of(usage));

        var status = guestTrackingService.verifierQuota("dev-123", "192.168.1.1", GuestTrackingService.TypeEssai.DIAGNOSTIC_PHOTO);

        assertFalse(status.autorise());
        assertTrue(status.motifRefus().contains("2 diagnostics photo gratuits"));
    }

    @Test
    @DisplayName("Plafond total atteint : 3 essais consommés, toute nouvelle requête est bloquée")
    void testPlafondTotalAtteint() {
        when(ipUsageRepository.findByIpAddressAndDateJour(eq("192.168.1.1"), any(LocalDate.class)))
                .thenReturn(Optional.empty());

        GuestUsage usage = GuestUsage.builder()
                .deviceId("dev-123")
                .nombreDiagnostics(1)
                .nombreQuestions(2)
                .totalEssais(3)
                .build();
        when(guestUsageRepository.findByDeviceId("dev-123"))
                .thenReturn(Optional.of(usage));

        var status = guestTrackingService.verifierQuota("dev-123", "192.168.1.1", GuestTrackingService.TypeEssai.QUESTION_CHAT);

        assertFalse(status.autorise());
        assertEquals(0, status.essaisRestants());
        assertTrue(status.motifRefus().contains("3 essais gratuits sont épuisés"));
    }

    @Test
    @DisplayName("Plafond IP journalier atteint : 15 essais depuis cette IP aujourd'hui")
    void testPlafondIpJournalierAtteint() {
        IpUsage ipUsage = IpUsage.builder()
                .ipAddress("10.0.0.1")
                .dateJour(LocalDate.now())
                .nombreEssais(15)
                .build();
        when(ipUsageRepository.findByIpAddressAndDateJour(eq("10.0.0.1"), any(LocalDate.class)))
                .thenReturn(Optional.of(ipUsage));

        var status = guestTrackingService.verifierQuota("dev-nouveau", "10.0.0.1", GuestTrackingService.TypeEssai.QUESTION_CHAT);

        assertFalse(status.autorise());
        assertTrue(status.motifRefus().contains("Trop de requêtes depuis ce réseau"));
    }

    @Test
    @DisplayName("Rattachement des diagnostics invités au compte utilisateur lors de la connexion")
    void testRattachementDonneesAuCompte() {
        User user = User.builder().id(42L).nomComplet("Modou Diop").build();

        List<Diagnostic> diagnostics = new ArrayList<>();
        diagnostics.add(Diagnostic.builder().id(1L).guestDeviceId("dev-123").agriculteur(null).build());
        diagnostics.add(Diagnostic.builder().id(2L).guestDeviceId("dev-123").agriculteur(null).build());

        when(diagnosticRepository.findByGuestDeviceIdOrderByDateAnalyseDesc("dev-123"))
                .thenReturn(diagnostics);

        int rattachés = guestTrackingService.rattacherDonneesAuCompte("dev-123", user);

        assertEquals(2, rattachés);
        assertEquals(user, diagnostics.get(0).getAgriculteur());
        assertEquals(user, diagnostics.get(1).getAgriculteur());
        verify(diagnosticRepository, times(2)).save(any(Diagnostic.class));
    }
}
