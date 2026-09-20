package backend.repository;

import backend.model.CycleHistory;
import backend.model.CycleStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

// Repository for accessing CycleHistory records in the database
public interface CycleHistoryRepository extends JpaRepository<CycleHistory, Long>{

    // Finds the CycleHistory record with the highest cycleNumber
    // Optional is used because the database may contain no cycle records
    Optional<CycleHistory> findTopByOrderByCycleNumberDesc();

    // Finds the CycleHistory record with the passed in status
    Optional<CycleHistory> findByStatus(CycleStatus status);

    // Finds all CycleHistory records with the passed in status
    List<CycleHistory> findAllByStatus(CycleStatus status);
}
