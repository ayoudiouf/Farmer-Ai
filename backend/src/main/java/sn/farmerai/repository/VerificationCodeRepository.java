package sn.farmerai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.farmerai.model.VerificationCode;

import java.time.LocalDateTime;
import java.util.Optional;

public interface VerificationCodeRepository extends JpaRepository<VerificationCode, Long> {

    Optional<VerificationCode> findTopByTelephoneAndConsommeFalseAndDateExpirationAfterOrderByDateCreationDesc(
            String telephone, LocalDateTime now);

    @Modifying
    @Query("UPDATE VerificationCode v SET v.consomme = true WHERE v.telephone = :telephone AND v.consomme = false")
    void invaliderAnciensCodes(@Param("telephone") String telephone);
}
