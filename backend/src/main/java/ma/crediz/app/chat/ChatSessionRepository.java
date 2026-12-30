package ma.crediz.app.chat;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatSessionRepository extends JpaRepository<ChatSession, Long> {

    Optional<ChatSession> findFirstByUserIdAndStatusOrderByCreatedAtDesc(Long userId, SessionStatus status);

    boolean existsByUserId(Long userId);

    long countByStatus(SessionStatus status);
}
