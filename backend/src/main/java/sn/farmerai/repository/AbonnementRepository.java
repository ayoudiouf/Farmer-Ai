package sn.farmerai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.farmerai.model.Abonnement;

import java.time.LocalDateTime;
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
}