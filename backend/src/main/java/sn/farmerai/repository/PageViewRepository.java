package sn.farmerai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.farmerai.model.PageView;

import java.time.LocalDateTime;
import java.util.List;

public interface PageViewRepository extends JpaRepository<PageView, Long> {

    @Query("SELECT COUNT(p) FROM PageView p WHERE p.createdAt >= :debut")
    long countPagesVuesDepuis(@Param("debut") LocalDateTime debut);

    @Query("SELECT COUNT(DISTINCT p.visitorId) FROM PageView p WHERE p.createdAt >= :debut")
    long countVisiteursUniquesDepuis(@Param("debut") LocalDateTime debut);

    @Query("SELECT p.path AS cle, COUNT(p) AS total FROM PageView p WHERE p.createdAt >= :debut GROUP BY p.path ORDER BY total DESC")
    List<StatClassement> topPagesVues(@Param("debut") LocalDateTime debut);

    List<PageView> findTop25ByOrderByCreatedAtDesc();

    /** Trafic par jour : [jour (date), visiteurs uniques du jour, pages vues]. Une seule requête pour toute la période. */
    @Query(value = "SELECT CAST(created_at AS DATE) AS jour, COUNT(DISTINCT visitor_id) AS visiteurs, COUNT(*) AS pages "
            + "FROM page_views WHERE created_at >= :debut GROUP BY CAST(created_at AS DATE)", nativeQuery = true)
    List<Object[]> traficParJour(@Param("debut") LocalDateTime debut);

    public interface StatClassement {
        String getCle();
        Long getTotal();
    }
}
