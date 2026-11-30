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

    public interface StatClassement {
        String getCle();
        Long getTotal();
    }
}
