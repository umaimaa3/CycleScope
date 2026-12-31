package backend.repository;

import backend.model.EnergyLog;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.LocalDate;
import java.util.List;

// Repository for accessing EnergyLog records in the database
// Every query takes the workspace ID. It extends Repository rather than
// JpaRepository, so there are no unscoped methods to call by mistake
public interface EnergyLogRepository extends Repository<EnergyLog, Long> {

    List<EnergyLog> findAllByWorkspaceIdOrderByLogDate(Long workspaceId);

    // Adds the day's rating or replaces it, in one statement, so two
    // simultaneous requests for the same day cannot conflict
    @Modifying
    @Query(value = """
            INSERT INTO energy_log (workspace_id, log_date, rating)
            VALUES (:workspaceId, :logDate, :rating)
            ON CONFLICT (workspace_id, log_date) DO UPDATE SET rating = excluded.rating
            """, nativeQuery = true)
    void saveRating(Long workspaceId, LocalDate logDate, int rating);

    // Returns the number of deleted ratings: 0 or 1
    int deleteByWorkspaceIdAndLogDate(Long workspaceId, LocalDate logDate);
}
