package sn.farmerai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sn.farmerai.model.UssdSession;

import java.time.LocalDateTime;
import java.util.List;

public interface UssdSessionRepository extends JpaRepository<UssdSession, Long> {

    boolean existsBySessionId(String sessionId);

    long countByDateSessionAfter(LocalDateTime dateDebut);

    long countByUserId(Long userId);

    List<UssdSession> findTop20ByUserIdOrderByDateSessionDesc(Long userId);
}
