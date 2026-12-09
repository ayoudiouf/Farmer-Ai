package sn.farmerai.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.farmerai.repository.AbonnementRepository;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Maintenance planifiée des abonnements PayDunya :
 * - « actif » dont la date de fin est dépassée → « expire » (persisté, plus calculé à l'affichage) ;
 * - « en_attente » depuis plus de 24 h → « echoue ».
 * Deux UPDATE en masse, idempotents : rejouer la tâche ne change rien de plus.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AbonnementMaintenanceTask {

    private final AbonnementRepository abonnementRepository;
    private final Clock clock;

    @Value("${app.abonnements.delai-echec-paiement-heures:24}")
    private long delaiEchecHeures = 24;

    public record Resultat(int abonnementsExpires, int paiementsEchoues) {}

    @Scheduled(fixedDelayString = "${app.abonnements.maintenance-intervalle-ms:900000}",
               initialDelayString = "${app.abonnements.maintenance-delai-initial-ms:60000}")
    @Transactional
    public Resultat executer() {
        LocalDateTime maintenant = LocalDateTime.now(clock);
        int expires = abonnementRepository.expirerAbonnementsEchus(maintenant);
        int echoues = abonnementRepository.marquerPaiementsEchoues(maintenant.minusHours(delaiEchecHeures));
        if (expires > 0 || echoues > 0) {
            log.info("Maintenance abonnements : {} abonnement(s) expiré(s), {} paiement(s) en attente marqué(s) échoué(s).",
                    expires, echoues);
        }
        return new Resultat(expires, echoues);
    }
}
