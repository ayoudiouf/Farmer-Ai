package sn.farmerai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sn.farmerai.model.ChatLog;

import java.time.LocalDateTime;
import java.util.List;

public interface ChatLogRepository extends JpaRepository<ChatLog, Long> {

    long countByDateQuestionAfter(LocalDateTime dateDebut);

    long countByUserId(Long userId);

    List<ChatLog> findTop20ByUserIdOrderByDateQuestionDesc(Long userId);
}
