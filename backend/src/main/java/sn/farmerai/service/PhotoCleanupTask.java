package sn.farmerai.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.farmerai.model.Diagnostic;
import sn.farmerai.repository.DiagnosticRepository;

import java.io.File;
import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class PhotoCleanupTask {

    private final DiagnosticRepository diagnosticRepository;

    /**
     * S'exécute chaque nuit à 03h00 pour purger les photos d'invités non rattachés
     * (user_id IS NULL ET guest_device_id IS NOT NULL) datant de plus de 30 jours.
     */
    @Scheduled(cron = "0 0 3 * * ?")
    @Transactional
    public void nettoyerPhotosInvitesExpirees() {
        LocalDateTime dateLimite = LocalDateTime.now().minusDays(30);
        List<Diagnostic> diagnosticsExpires = diagnosticRepository
                .findByAgriculteurIsNullAndGuestDeviceIdIsNotNullAndDateAnalyseBefore(dateLimite);

        if (diagnosticsExpires.isEmpty()) {
            log.info("Nettoyage photos invités : Aucun diagnostic orphelin de plus de 30 jours.");
            return;
        }

        log.info("Nettoyage photos invités : {} diagnostic(s) orphelin(s) de plus de 30 jours à purger.",
                diagnosticsExpires.size());

        int fichiersSupprimes = 0;
        int fichiersAbsents = 0;

        for (Diagnostic d : diagnosticsExpires) {
            if (d.getUrlPhoto() != null && !d.getUrlPhoto().isBlank()) {
                try {
                    File file = new File(d.getUrlPhoto());
                    if (file.exists() && file.isFile()) {
                        if (file.delete()) {
                            fichiersSupprimes++;
                        } else {
                            log.warn("Échec suppression physique fichier : {}", d.getUrlPhoto());
                        }
                    } else {
                        // Tolérance aux fichiers déjà absents du disque
                        fichiersAbsents++;
                        log.debug("Fichier photo déjà inexistant sur disque : {}", d.getUrlPhoto());
                    }
                } catch (Exception e) {
                    log.error("Erreur lors de la suppression du fichier {} : {}", d.getUrlPhoto(), e.getMessage());
                }
            }
            diagnosticRepository.delete(d);
        }

        log.info("Nettoyage terminé : {} enregistrements supprimés, {} fichiers physiques supprimés, {} fichiers déjà absents.",
                diagnosticsExpires.size(), fichiersSupprimes, fichiersAbsents);
    }
}
