package backend.repository;

import backend.model.SymptomLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

// Repository for accessing SymptomLog records in the database
// Every query takes the workspace ID, so one demo session can never reach
// another session's records. Do not use the inherited unscoped methods
// (findAll, findById, deleteById) for visitor data
public interface SymptomLogRepository extends JpaRepository<SymptomLog, Long> {

    // Spring Data JPA derives the query from the method name:
    // Finds the workspace's symptoms recorded on the specified date
    List<SymptomLog> findByWorkspaceIdAndLogDate(Long workspaceId, LocalDate logDate);

    List<SymptomLog> findAllByWorkspaceId(Long workspaceId);

    Optional<SymptomLog> findByIdAndWorkspaceId(Long id, Long workspaceId);
}
