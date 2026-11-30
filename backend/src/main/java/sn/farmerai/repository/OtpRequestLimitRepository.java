package sn.farmerai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.farmerai.model.OtpRequestLimit;

import java.time.LocalDateTime;

public interface OtpRequestLimitRepository extends JpaRepository<OtpRequestLimit, Long> {

    @Query("SELECT COALESCE(SUM(o.compteur), 0) FROM OtpRequestLimit o " +
           "WHERE o.identifiant = :identifiant AND o.typeIdentifiant = :type AND o.fenetreTemps >= :depuis")
    long compterDemandesRecentes(@Param("identifiant") String identifiant,
                                @Param("type") String type,
                                @Param("depuis") LocalDateTime depuis);

    @Query("SELECT COALESCE(SUM(o.compteur), 0) FROM OtpRequestLimit o " +
           "WHERE o.typeIdentifiant = 'PHONE' AND o.fenetreTemps >= :debutJournee")
    long compterTotalDemandesJournee(@Param("debutJournee") LocalDateTime debutJournee);
}
