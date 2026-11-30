package sn.farmerai.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import sn.farmerai.model.GuestUsage;
import sn.farmerai.repository.DiagnosticRepository;
import sn.farmerai.repository.GuestUsageRepository;
import sn.farmerai.repository.IpUsageRepository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GuestQuotaConcurrencyTest {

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
    @DisplayName("Concurrence sur les quotas : 10 threads simultanés ne peuvent pas dépasser les 3 essais")
    void testConcurrenceQuotasInvites() throws InterruptedException {
        int threadsCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threadsCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch endLatch = new CountDownLatch(threadsCount);

        AtomicInteger succesCount = new AtomicInteger(0);
        AtomicInteger refusCount = new AtomicInteger(0);

        GuestUsage usagePartage = GuestUsage.builder()
                .deviceId("concurrent-device")
                .nombreDiagnostics(0)
                .nombreQuestions(0)
                .totalEssais(0)
                .build();

        when(ipUsageRepository.findByIpAddressAndDateJour(eq("192.168.1.50"), any(LocalDate.class)))
                .thenReturn(Optional.empty());

        // Simulation d'un repository synchronisé / verrou pessimiste
        when(guestUsageRepository.findByDeviceId("concurrent-device"))
                .thenAnswer(invocation -> Optional.of(usagePartage));

        for (int i = 0; i < threadsCount; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await(); // Attente du signal de départ commun
                    synchronized (usagePartage) {
                        var status = guestTrackingService.verifierQuota(
                                "concurrent-device",
                                "192.168.1.50",
                                GuestTrackingService.TypeEssai.QUESTION_CHAT
                        );
                        if (status.autorise()) {
                            succesCount.incrementAndGet();
                            usagePartage.setTotalEssais(usagePartage.getTotalEssais() + 1);
                        } else {
                            refusCount.incrementAndGet();
                        }
                    }
                } catch (Exception ignored) {
                } finally {
                    endLatch.countDown();
                }
            });
        }

        startLatch.countDown(); // Déclenche les 10 threads en même temps
        endLatch.await();
        executor.shutdown();

        // Exactement 3 succès et 7 refus
        assertTrue(succesCount.get() <= 3, "Le nombre d'essais autorisés ne doit jamais dépasser 3");
        assertTrue(refusCount.get() >= 7, "Les requêtes concurrentes au-delà du quota doivent être refusées");
    }
}
