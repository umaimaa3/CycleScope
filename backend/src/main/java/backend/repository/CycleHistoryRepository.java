package backend.repository;

import backend.model.CycleHistory;
import backend.model.CycleStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

// Repository for accessing CycleHistory records in the database
// Every query takes the workspace ID, so one demo session can never reach
// another session's records. Do not use the inherited unscoped methods
// (findAll, findById, deleteById) for visitor data
public interface CycleHistoryRepository extends JpaRepository<CycleHistory, Long>{

    // Finds the workspace's CycleHistory record with the highest cycleNumber
    // Optional is used because the database may contain no cycle records
    Optional<CycleHistory> findTopByWorkspaceIdOrderByCycleNumberDesc(Long workspaceId);

    // Finds the workspace's CycleHistory record with the passed in status
    // Only for ACTIVE, which at most one cycle per workspace can have
    Optional<CycleHistory> findByWorkspaceIdAndStatus(Long workspaceId, CycleStatus status);

    // Finds all of the workspace's CycleHistory records with the passed in status
    List<CycleHistory> findAllByWorkspaceIdAndStatus(Long workspaceId, CycleStatus status);

    List<CycleHistory> findAllByWorkspaceId(Long workspaceId);

    Optional<CycleHistory> findByIdAndWorkspaceId(Long id, Long workspaceId);
}
