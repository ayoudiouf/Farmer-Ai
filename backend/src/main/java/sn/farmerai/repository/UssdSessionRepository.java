package sn.farmerai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sn.farmerai.model.UssdSession;

import java.time.LocalDateTime;

public interface UssdSessionRepository extends JpaRepository<UssdSession, Long> {

    boolean existsBySessionId(String sessionId);

    long countByDateSessionAfter(LocalDateTime dateDebut);
}
