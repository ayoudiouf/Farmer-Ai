package sn.farmerai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.farmerai.model.User;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    Optional<User> findByTelephone(String telephone);
    Optional<User> findFirstByTelephoneIn(Collection<String> telephones);
    boolean existsByTelephone(String telephone);
    boolean existsByTelephoneIn(Collection<String> telephones);
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    Optional<User> findByGoogleId(String googleId);

    long countByDateCreationAfter(LocalDateTime dateDebut);
    List<User> findTop10ByOrderByDateCreationDesc();

    @Query("SELECT u.region AS cle, COUNT(u) AS total FROM User u WHERE u.region IS NOT NULL AND u.region != '' GROUP BY u.region ORDER BY total DESC")
    List<PageViewRepository.StatClassement> topRegions();

    /** Écriture directe de la dernière connexion (évite d'écraser les autres colonnes d'un User détaché). */
    @Modifying
    @Query("UPDATE User u SET u.derniereConnexion = :date WHERE u.id = :id")
    int marquerConnexion(@Param("id") Long id, @Param("date") LocalDateTime date);

    /** Inscriptions par jour : [jour (date), total]. Une seule requête pour toute la période. */
    @Query(value = "SELECT CAST(date_creation AS DATE) AS jour, COUNT(*) AS total FROM users "
            + "WHERE date_creation >= :debut GROUP BY CAST(date_creation AS DATE)", nativeQuery = true)
    List<Object[]> inscriptionsParJour(@Param("debut") LocalDateTime debut);
}
