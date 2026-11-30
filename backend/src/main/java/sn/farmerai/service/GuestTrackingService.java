package sn.farmerai.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.farmerai.model.Diagnostic;
import sn.farmerai.model.GuestUsage;
import sn.farmerai.model.IpUsage;
import sn.farmerai.model.User;
import sn.farmerai.repository.DiagnosticRepository;
import sn.farmerai.repository.GuestUsageRepository;
import sn.farmerai.repository.IpUsageRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class GuestTrackingService {

    public enum TypeEssai { DIAGNOSTIC_PHOTO, QUESTION_CHAT }

    public record QuotaStatus(
            boolean autorise,
            int totalEssaisEffectues,
            int maxTotalEssais,
            int diagnosticsEffectues,
            int maxDiagnostics,
            int essaisRestants,
            String motifRefus
    ) {}

    private final GuestUsageRepository guestUsageRepository;
    private final IpUsageRepository ipUsageRepository;
    private final DiagnosticRepository diagnosticRepository;

    @Value("${app.auth.guest.max-total-essais:3}")
    private int maxTotalEssais;

    @Value("${app.auth.guest.max-diagnostics-photo:2}")
    private int maxDiagnostics;

    @Value("${app.auth.guest.max-essais-par-ip-jour:15}")
    private int maxEssaisIpJour;

    @Transactional(readOnly = true)
    public QuotaStatus verifierQuota(String deviceId, String ipAddress, TypeEssai type) {
        if (deviceId == null || deviceId.isBlank()) {
            return new QuotaStatus(false, 0, maxTotalEssais, 0, maxDiagnostics, 0, "Identifiant d'appareil manquant.");
        }

        // 1. Vérification limite IP journalière (large pour IP mobiles partagées)
        LocalDate aujourdhui = LocalDate.now();
        int essaisIpAujourdhui = ipUsageRepository.findByIpAddressAndDateJour(ipAddress, aujourdhui)
                .map(IpUsage::getNombreEssais)
                .orElse(0);

        if (essaisIpAujourdhui >= maxEssaisIpJour) {
            log.warn("Quota IP journalier atteint pour IP : {}", ipAddress);
            return new QuotaStatus(false, maxTotalEssais, maxTotalEssais, maxDiagnostics, maxDiagnostics, 0,
                    "Trop de requêtes depuis ce réseau aujourd'hui. Connectez-vous pour continuer.");
        }

        // 2. Vérification quota Device ID
        GuestUsage usage = guestUsageRepository.findByDeviceId(deviceId).orElse(null);
        int total = (usage != null) ? usage.getTotalEssais() : 0;
        int diag = (usage != null) ? usage.getNombreDiagnostics() : 0;
        int restants = Math.max(0, maxTotalEssais - total);

        if (total >= maxTotalEssais) {
            return new QuotaStatus(false, total, maxTotalEssais, diag, maxDiagnostics, 0,
                    "Vos 3 essais gratuits sont épuisés. Connectez-vous pour continuer.");
        }

        if (type == TypeEssai.DIAGNOSTIC_PHOTO && diag >= maxDiagnostics) {
            return new QuotaStatus(false, total, maxTotalEssais, diag, maxDiagnostics, restants,
                    "Vous avez utilisé vos 2 diagnostics photo gratuits. Connectez-vous pour continuer.");
        }

        return new QuotaStatus(true, total, maxTotalEssais, diag, maxDiagnostics, restants, null);
    }

    @Transactional
    public void enregistrerEssai(String deviceId, String ipAddress, TypeEssai type) {
        if (deviceId == null || deviceId.isBlank()) return;

        // Incrémentation Device ID
        GuestUsage usage = guestUsageRepository.findByDeviceId(deviceId)
                .orElseGet(() -> GuestUsage.builder()
                        .deviceId(deviceId)
                        .nombreDiagnostics(0)
                        .nombreQuestions(0)
                        .totalEssais(0)
                        .premierEssai(LocalDateTime.now())
                        .build());

        if (type == TypeEssai.DIAGNOSTIC_PHOTO) {
            usage.setNombreDiagnostics(usage.getNombreDiagnostics() + 1);
        } else {
            usage.setNombreQuestions(usage.getNombreQuestions() + 1);
        }
        usage.setTotalEssais(usage.getTotalEssais() + 1);
        usage.setDernierEssai(LocalDateTime.now());
        guestUsageRepository.save(usage);

        // Incrémentation IP journalière
        LocalDate aujourdhui = LocalDate.now();
        IpUsage ipUsage = ipUsageRepository.findByIpAddressAndDateJour(ipAddress, aujourdhui)
                .orElseGet(() -> IpUsage.builder()
                        .ipAddress(ipAddress)
                        .dateJour(aujourdhui)
                        .nombreEssais(0)
                        .build());

        ipUsage.setNombreEssais(ipUsage.getNombreEssais() + 1);
        ipUsageRepository.save(ipUsage);
    }

    @Transactional
    public int rattacherDonneesAuCompte(String deviceId, User user) {
        if (deviceId == null || deviceId.isBlank() || user == null) return 0;

        List<Diagnostic> diagnosticsInvites = diagnosticRepository.findByGuestDeviceIdOrderByDateAnalyseDesc(deviceId);
        int rattachés = 0;
        for (Diagnostic d : diagnosticsInvites) {
            if (d.getAgriculteur() == null) {
                d.setAgriculteur(user);
                diagnosticRepository.save(d);
                rattachés++;
            }
        }
        log.info("{} diagnostic(s) invité(s) de l'appareil {} rattaché(s) à l'utilisateur #{}",
                rattachés, deviceId, user.getId());
        return rattachés;
    }
}
