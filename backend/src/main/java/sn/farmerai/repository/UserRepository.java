package sn.farmerai.repository;

import sn.farmerai.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByTelephone(String telephone);
    Optional<User> findFirstByTelephoneIn(java.util.Collection<String> telephones);
    boolean existsByTelephone(String telephone);
    boolean existsByTelephoneIn(java.util.Collection<String> telephones);
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    Optional<User> findByGoogleId(String googleId);

    long countByDateCreationAfter(java.time.LocalDateTime dateDebut);
    java.util.List<User> findTop10ByOrderByDateCreationDesc();

    @org.springframework.data.jpa.repository.Query("SELECT u.region AS cle, COUNT(u) AS total FROM User u WHERE u.region IS NOT NULL AND u.region != '' GROUP BY u.region ORDER BY total DESC")
    java.util.List<PageViewRepository.StatClassement> topRegions();
}

