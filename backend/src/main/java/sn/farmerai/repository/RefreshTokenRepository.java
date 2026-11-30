package sn.farmerai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.farmerai.model.RefreshToken;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHashAndRevoqueFalseAndDateExpirationAfter(
            String tokenHash, LocalDateTime now);

    @Modifying
    @Query("UPDATE RefreshToken r SET r.revoque = true WHERE r.user.id = :userId")
    void revoquerTousPourUtilisateur(@Param("userId") Long userId);

    @Query("SELECT r FROM RefreshToken r JOIN FETCH r.user WHERE r.revoque = false AND r.dateExpiration > :now ORDER BY r.dateCreation DESC")
    List<RefreshToken> findActiveSessions(@Param("now") LocalDateTime now);
}
