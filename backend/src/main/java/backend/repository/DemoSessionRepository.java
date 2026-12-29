package backend.repository;

import backend.model.DemoSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

// Repository for accessing DemoSession records in the database
public interface DemoSessionRepository extends JpaRepository<DemoSession, Long> {

    Optional<DemoSession> findByToken(UUID token);
}
