package backend.service;

import backend.model.CycleHistory;
import backend.model.CycleStatus;
import backend.repository.CycleHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Comparator;

// Service layer responsible for cycle-history business logic and persistence
@Service
public class CycleHistoryService {

    // Repository used to retrieve and persist cycle-history records
    private final CycleHistoryRepository cycleHistoryRepository;

    // Constructor injection provides the repository dependency
    public CycleHistoryService(CycleHistoryRepository cycleHistoryRepository) {
        this.cycleHistoryRepository = cycleHistoryRepository;
    }

    // Saves a cycle-history record to the database
    public CycleHistory saveCycleHistory(CycleHistory cycleHistory) {
        return cycleHistoryRepository.save(cycleHistory);
    }

    // Retrieves all cycle-history records
    public List<CycleHistory> getAllCycles() {
        return cycleHistoryRepository.findAll();
    }

    // Retrieves a cycle by its database ID
    // Optional handles the case where no matching cycle exists
    public Optional<CycleHistory> getCycleById(Long id) {
        return cycleHistoryRepository.findById(id);
    }

    // Retrieves the cycle with the highest cycle number
    // Used to identify the latest cycle in the user's history
    public Optional<CycleHistory> getLatestCycle() {
        return cycleHistoryRepository.findTopByOrderByCycleNumberDesc();
    }

    // Generates the next sequential cycle number
    // Starts at 1 when no cycle history exists yet
    private int getNextCycleNumber() {
        return getLatestCycle()
                .map(cycle -> cycle.getCycleNumber() + 1)
                .orElse(1);
    }

    // Finds the cycle with the highest cycle number below the current cycle
    // Used to calculate the previous cycle's actual length once the current
    // cycle's actual start date has been confirmed
    public Optional<CycleHistory> getPreviousCycle(CycleHistory currentCycle) {

        return getAllCycles()
                .stream()
                .filter(cycle ->
                        cycle.getCycleNumber() < currentCycle.getCycleNumber()
                )
                .max(Comparator.comparing(CycleHistory::getCycleNumber));
    }

    // Calculates the actual cycle length of the previous cycle once
    // the current cycle's actual start date is known
    private void calculatePreviousCycleLength(
            CycleHistory previousCycle,
            LocalDate newStartDate) {

        if (previousCycle.getActualStartDate() == null) {
            return;
        }

        long cycleLength = ChronoUnit.DAYS.between(
                previousCycle.getActualStartDate(),
                newStartDate
        );

        previousCycle.setActualCycleLength((int) cycleLength);
    }

    // Calculates the actual period length of a cycle once 
    // the actual period start and end dates are confirmed
    private void calculateActualPeriodLength(CycleHistory cycle) {
        if (cycle.getActualStartDate() == null ||
            cycle.getActualEndDate() == null) {
            return;
        }

        long periodLength = ChronoUnit.DAYS.between(
            cycle.getActualStartDate(),
            cycle.getActualEndDate()
        ) + 1;

        cycle.setActualPeriodLength((int) periodLength);
    }

    // Finds the cycle with the ACTIVE status 
    public Optional<CycleHistory> getCurrentCycle() {
        return cycleHistoryRepository.findByStatus(CycleStatus.ACTIVE);
    }

    // Marks the current active cycle as anomalous so it can be excluded 
    // from future historical prediction statistics 
    public void markCurrentCycleAsAnomaly() { 

        Optional<CycleHistory> currentCycle = getCurrentCycle(); 

        if (currentCycle.isPresent()) { 
            
            CycleHistory cycle = currentCycle.get();

            cycle.setAnomaly(true); 
            
            cycleHistoryRepository.save(cycle); 
        } 
    }

    // A period start is valid when a date is provided and it falls after
    // the latest recorded cycle's start, so every completed cycle has
    // an actual cycle length of at least one day
    private boolean isValidPeriodStart(LocalDate actualStartDate) {

        if (actualStartDate == null) {
            return false;
        }

        return getLatestCycle()
                .map(CycleHistory::getActualStartDate)
                .map(actualStartDate::isAfter)
                .orElse(true);
    }

    // Records a new period start by completing the current cycle
    // and creating a new active cycle
    //
    // Returns an empty Optional without saving anything if the start date is invalid
    // @Transactional ensures both saves succeed or roll back together
    @Transactional
    public Optional<CycleHistory> recordPeriodStart(LocalDate actualStartDate) {

        if (!isValidPeriodStart(actualStartDate)) {
            return Optional.empty();
        }

        Optional<CycleHistory> currentCycle = getCurrentCycle();

        if (currentCycle.isPresent()) {
            CycleHistory previousCycle = currentCycle.get();

            calculatePreviousCycleLength(
                    previousCycle,
                    actualStartDate
            );

            previousCycle.setStatus(CycleStatus.COMPLETED);

            cycleHistoryRepository.save(previousCycle);
        }   

        CycleHistory newCycle = new CycleHistory(
                getNextCycleNumber(),
                actualStartDate
        );

        cycleHistoryRepository.save(newCycle);

        return Optional.of(newCycle);
    }

    // Records the actual period end date and calculates the observed period length
    public Optional<CycleHistory> recordPeriodEnd(
            Long id,
            LocalDate actualEndDate) {

        Optional<CycleHistory> cycle = getCycleById(id);

        if (cycle.isEmpty()) {
            return Optional.empty();
        }

        CycleHistory currentCycle = cycle.get();

        if (currentCycle.getStatus() != CycleStatus.ACTIVE) {
            return Optional.empty();
        }

        currentCycle.setActualEndDate(actualEndDate);

        calculateActualPeriodLength(currentCycle);

        cycleHistoryRepository.save(currentCycle);

        return Optional.of(currentCycle);
    }

}
