package backend.repository;

import backend.model.CycleData;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

// Repository for accessing the user's CycleData configuration
// Every query takes the workspace ID, so one demo session can never reach
// another session's records. Do not use the inherited unscoped methods
// (findAll, findById, deleteById) for visitor data
public interface CycleRepository extends JpaRepository<CycleData, Long> {

    // A workspace has at most one configuration (unique constraint)
    Optional<CycleData> findByWorkspaceId(Long workspaceId);
}
