package sn.farmerai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.farmerai.model.Abonnement;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AbonnementRepository extends JpaRepository<Abonnement, Long> {
    Optional<Abonnement> findByReferencePaiement(String referencePaiement);

    List<Abonnement> findTop25ByOrderByDateDebutDesc();

    long countByStatut(String statut);

    long countByStatutAndDateDebutAfter(String statut, LocalDateTime debut);

    @Query("SELECT COALESCE(SUM(a.montant), 0) FROM Abonnement a WHERE a.statut = 'actif'")
    Long sumTotalRevenuActif();

    @Query("SELECT COALESCE(SUM(a.montant), 0) FROM Abonnement a WHERE a.statut = 'actif' AND a.dateDebut >= :debut")
    Long sumRevenuDepuis(@Param("debut") LocalDateTime debut);

    /** Historique complet des paiements PayDunya d'un utilisateur (user_id est stocké en texte depuis V1). */
    List<Abonnement> findByUserIdOrderByDateDebutDesc(String userId);

    /** Abonnements en cours (actifs et non échus) pour un lot d'utilisateurs : une requête par page de la liste admin. */
    @Query("SELECT a FROM Abonnement a WHERE a.userId IN :userIds AND a.statut = 'actif' "
            + "AND (a.dateFin IS NULL OR a.dateFin > :maintenant) ORDER BY a.dateDebut DESC")
    List<Abonnement> findEnCoursPourUtilisateurs(@Param("userIds") Collection<String> userIds,
                                                 @Param("maintenant") LocalDateTime maintenant);

    /** Tâche planifiée : passe à « expire » les abonnements actifs dont l'échéance est dépassée. */
    @Modifying
    @Query("UPDATE Abonnement a SET a.statut = 'expire' WHERE a.statut = 'actif' AND a.dateFin IS NOT NULL AND a.dateFin < :maintenant")
    int expirerAbonnementsEchus(@Param("maintenant") LocalDateTime maintenant);

    /** Tâche planifiée : passe à « echoue » les paiements restés « en_attente » depuis la date limite. */
    @Modifying
    @Query("UPDATE Abonnement a SET a.statut = 'echoue' WHERE a.statut = 'en_attente' AND a.dateDebut < :limite")
    int marquerPaiementsEchoues(@Param("limite") LocalDateTime limite);
}
