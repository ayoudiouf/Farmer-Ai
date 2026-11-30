package sn.farmerai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sn.farmerai.model.ChatLog;

import java.time.LocalDateTime;

public interface ChatLogRepository extends JpaRepository<ChatLog, Long> {

    long countByDateQuestionAfter(LocalDateTime dateDebut);
}
