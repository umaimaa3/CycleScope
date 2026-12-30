package backend.repository;

import backend.model.DemoSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

// Repository for accessing DemoSession records in the database
public interface DemoSessionRepository extends JpaRepository<DemoSession, Long> {

    Optional<DemoSession> findByToken(UUID token);

    // Does nothing if the session has just been deleted
    @Modifying
    @Query("UPDATE DemoSession s SET s.lastActiveAt = :now WHERE s.id = :id")
    void recordActivity(Long id, Instant now);

    // The database also deletes everything in the sessions' workspaces
    @Modifying
    @Query("DELETE FROM DemoSession s WHERE s.lastActiveAt <= :cutoff")
    int deleteInactiveSince(Instant cutoff);
}
