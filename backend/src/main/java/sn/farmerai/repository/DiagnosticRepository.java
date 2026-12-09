package sn.farmerai.repository;

import sn.farmerai.model.Diagnostic;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface DiagnosticRepository extends JpaRepository<Diagnostic, Long> {
    List<Diagnostic> findByAgriculteur_IdOrderByDateAnalyseDesc(Long userId);
    List<Diagnostic> findByGuestDeviceIdOrderByDateAnalyseDesc(String guestDeviceId);
    List<Diagnostic> findByAgriculteurIsNullAndGuestDeviceIdIsNotNullAndDateAnalyseBefore(LocalDateTime dateLimite);

    long countByDateAnalyseAfter(LocalDateTime dateDebut);

    @Query("SELECT d.cultureConcernee AS cle, COUNT(d) AS total FROM Diagnostic d WHERE d.dateAnalyse >= :debut AND d.cultureConcernee IS NOT NULL GROUP BY d.cultureConcernee ORDER BY total DESC")
    List<PageViewRepository.StatClassement> topCultures(@Param("debut") LocalDateTime debut);

    @Query("SELECT d.maladieDetectee AS cle, COUNT(d) AS total FROM Diagnostic d WHERE d.dateAnalyse >= :debut AND d.maladieDetectee IS NOT NULL GROUP BY d.maladieDetectee ORDER BY total DESC")
    List<PageViewRepository.StatClassement> topMaladies(@Param("debut") LocalDateTime debut);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "agriculteur")
    List<Diagnostic> findTop15ByOrderByDateAnalyseDesc();

    List<Diagnostic> findTop10ByAgriculteur_IdOrderByDateAnalyseDesc(Long userId);

    long countByAgriculteur_Id(Long userId);

    /** Diagnostics par jour : [jour (date), total]. Une seule requête pour toute la période. */
    @Query(value = "SELECT CAST(date_analyse AS DATE) AS jour, COUNT(*) AS total FROM diagnostics "
            + "WHERE date_analyse >= :debut GROUP BY CAST(date_analyse AS DATE)", nativeQuery = true)
    List<Object[]> diagnosticsParJour(@Param("debut") LocalDateTime debut);
}
