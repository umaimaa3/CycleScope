package backend.service;

import backend.exception.ConflictException;
import backend.exception.InvalidRequestException;
import backend.exception.NotFoundException;
import backend.model.CycleHistory;
import backend.model.CycleStatus;
import backend.prediction.engine.PredictionEngine;
import backend.prediction.engine.PredictionState;
import backend.repository.CycleHistoryRepository;
import backend.workspace.CurrentWorkspace;
import backend.workspace.VisitorClock;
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

    // Provides the predicted cycle length used to decide whether a
    // completed cycle reached the Ghost threshold
    private final HistoricalStatisticsService historicalStatisticsService;

    // Provides the visitor's date for rejecting future period dates
    private final VisitorClock visitorClock;

    // Identifies the workspace all queries are limited to
    private final CurrentWorkspace currentWorkspace;

    // Constructor injection provides the repository, statistics, clock, and
    // workspace dependencies
    public CycleHistoryService(
            CycleHistoryRepository cycleHistoryRepository,
            HistoricalStatisticsService historicalStatisticsService,
            VisitorClock visitorClock,
            CurrentWorkspace currentWorkspace) {
        this.cycleHistoryRepository = cycleHistoryRepository;
        this.historicalStatisticsService = historicalStatisticsService;
        this.visitorClock = visitorClock;
        this.currentWorkspace = currentWorkspace;
    }

    // Retrieves all cycle-history records in the current workspace
    public List<CycleHistory> getAllCycles() {
        return cycleHistoryRepository.findAllByWorkspaceId(currentWorkspace.getId());
    }

    // Retrieves a cycle by its database ID
    // Empty when no cycle has this ID or it belongs to another workspace
    public Optional<CycleHistory> getCycleById(Long id) {
        return cycleHistoryRepository.findByIdAndWorkspaceId(id, currentWorkspace.getId());
    }

    // Retrieves the cycle with the highest cycle number
    // Used to identify the latest cycle in the user's history
    public Optional<CycleHistory> getLatestCycle() {
        return cycleHistoryRepository.findTopByWorkspaceIdOrderByCycleNumberDesc(
                currentWorkspace.getId());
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

    // Flags a completing cycle as anomalous when its actual length reached the
    // Ghost threshold, using the same comparison as the GHOST prediction state.
    // Anomalous cycles are excluded from historical statistics.
    private void markAnomalyIfGhostThresholdReached(
            CycleHistory completingCycle,
            int predictedCycleLength) {

        Integer actualCycleLength = completingCycle.getActualCycleLength();

        if (actualCycleLength != null &&
                PredictionEngine.reachesGhostThreshold(actualCycleLength, predictedCycleLength)) {
            completingCycle.setAnomaly(true);
        }
    }

    // Finds the cycle with the ACTIVE status 
    public Optional<CycleHistory> getCurrentCycle() {
        return cycleHistoryRepository.findByWorkspaceIdAndStatus(
                currentWorkspace.getId(), CycleStatus.ACTIVE);
    }

    // A period start must be provided, must not be in the future, and must
    // fall after the latest recorded cycle's start, so every completed
    // cycle has an actual cycle length of at least one day
    private void validatePeriodStart(LocalDate actualStartDate) {

        if (actualStartDate == null) {
            throw new InvalidRequestException("actualStartDate is required.");
        }

        if (actualStartDate.isAfter(visitorClock.today())) {
            throw new InvalidRequestException("actualStartDate cannot be in the future.");
        }

        boolean afterLatestStart = getLatestCycle()
                .map(CycleHistory::getActualStartDate)
                .map(actualStartDate::isAfter)
                .orElse(true);

        if (!afterLatestStart) {
            throw new InvalidRequestException(
                    "actualStartDate must be after the latest recorded period start.");
        }

        Optional<CycleHistory> activeCycle = getCurrentCycle();

        if (activeCycle.isPresent()) {
            validateAgainstActiveCycle(activeCycle.get(), actualStartDate);
        }
    }

    // A new period cannot start inside the active cycle's current period, or
    // less than PredictionEngine.MINIMUM_CYCLE_LENGTH days after its start
    private void validateAgainstActiveCycle(CycleHistory activeCycle, LocalDate actualStartDate) {

        LocalDate cycleStart = activeCycle.getActualStartDate();
        LocalDate loggedEnd = activeCycle.getActualEndDate();

        // The predicted period length is only needed when no end is logged
        int predictedPeriodLength = loggedEnd == null
                ? historicalStatisticsService.getPredictedPeriodLength()
                : 0;

        LocalDate currentPeriodEnd = PredictionEngine.calculateCurrentPeriodEndDate(
                cycleStart, loggedEnd, predictedPeriodLength);

        if (!actualStartDate.isAfter(currentPeriodEnd)) {
            throw new InvalidRequestException(
                    "This date is part of the current period. Log it as the period end instead.");
        }

        LocalDate earliestStart = PredictionEngine.calculateEarliestNextStartDate(
                cycleStart, loggedEnd, predictedPeriodLength);

        if (actualStartDate.isBefore(earliestStart)) {
            throw new InvalidRequestException(
                    "A new period can start at the earliest on " + earliestStart
                            + ", " + PredictionEngine.MINIMUM_CYCLE_LENGTH
                            + " days after the current cycle's start.");
        }
    }

    // Records a new period start by completing the current cycle
    // and creating a new active cycle. startDateUncertain is stored on the new
    // cycle; it does not affect anomaly marking of the completed cycle
    //
    // Throws InvalidRequestException without saving anything if the start date is invalid
    // @Transactional ensures both saves succeed or roll back together
    @Transactional
    public CycleHistory recordPeriodStart(LocalDate actualStartDate, boolean startDateUncertain) {

        validatePeriodStart(actualStartDate);

        Optional<CycleHistory> currentCycle = getCurrentCycle();

        if (currentCycle.isPresent()) {
            CycleHistory previousCycle = currentCycle.get();

            // Read the predicted length while the cycle is still active, so it
            // is the same value the prediction used before this start was recorded
            int predictedCycleLength =
                    historicalStatisticsService.getPredictedCycleLength();

            calculatePreviousCycleLength(
                    previousCycle,
                    actualStartDate
            );

            markAnomalyIfGhostThresholdReached(previousCycle, predictedCycleLength);

            previousCycle.setStatus(CycleStatus.COMPLETED);

            cycleHistoryRepository.save(previousCycle);

            // Write the completion before inserting the new cycle, so the
            // workspace never has two ACTIVE cycles
            cycleHistoryRepository.flush();
        }   

        CycleHistory newCycle = new CycleHistory(
                getNextCycleNumber(),
                actualStartDate
        );

        newCycle.setWorkspaceId(currentWorkspace.getId());
        newCycle.setStartDateUncertain(startDateUncertain);

        cycleHistoryRepository.save(newCycle);

        return newCycle;
    }

    // Records the actual period end date and calculates the observed period length
    //
    // The end date must be provided, must not be before the cycle's start
    // or in the future, and can only be recorded for the active cycle.
    // Recording it again replaces the previous end date.
    public CycleHistory recordPeriodEnd(
            Long id,
            LocalDate actualEndDate) {

        CycleHistory currentCycle = getCycleById(id)
                .orElseThrow(() -> new NotFoundException("Cycle " + id + " was not found."));

        if (actualEndDate == null) {
            throw new InvalidRequestException("actualEndDate is required.");
        }

        if (currentCycle.getStatus() != CycleStatus.ACTIVE) {
            throw new ConflictException(
                    "A period end can only be recorded for the active cycle.");
        }

        if (actualEndDate.isBefore(currentCycle.getActualStartDate())) {
            throw new InvalidRequestException(
                    "actualEndDate cannot be before the cycle's start date.");
        }

        if (actualEndDate.isAfter(visitorClock.today())) {
            throw new InvalidRequestException("actualEndDate cannot be in the future.");
        }

        LocalDate latestEndDate = currentCycle.getActualStartDate()
                .plusDays(PredictionEngine.MAXIMUM_PERIOD_LENGTH - 1);

        if (actualEndDate.isAfter(latestEndDate)) {
            throw new InvalidRequestException("A period can last at most "
                    + PredictionEngine.MAXIMUM_PERIOD_LENGTH + " days.");
        }

        currentCycle.setActualEndDate(actualEndDate);

        calculateActualPeriodLength(currentCycle);

        cycleHistoryRepository.save(currentCycle);

        return currentCycle;
    }

    // Finds a cycle that a correction may change: it must exist (404)
    // and be the active cycle (409)
    private CycleHistory getActiveCycleForCorrection(Long id, String action) {

        CycleHistory cycle = getCycleById(id)
                .orElseThrow(() -> new NotFoundException("Cycle " + id + " was not found."));

        if (cycle.getStatus() != CycleStatus.ACTIVE) {
            throw new ConflictException(action + " is only possible for the active cycle.");
        }

        return cycle;
    }

    // Undoes the latest period start: deletes the active cycle and reopens the
    // previous cycle as ACTIVE, clearing the values set when it was completed
    // (its actual cycle length and anomaly flag). Its period end, uncertain
    // start, and still-late answer are kept. With no previous cycle, the
    // prediction falls back to CycleData.lastPeriod.
    //
    // @Transactional ensures the deletion and the reopening succeed or roll back together
    @Transactional
    public void undoLatestPeriodStart(Long id) {

        CycleHistory activeCycle = getActiveCycleForCorrection(id, "Undoing a period start");

        Optional<CycleHistory> previousCycle = getPreviousCycle(activeCycle);

        // Delete and flush first, so there is never more than one ACTIVE cycle
        cycleHistoryRepository.delete(activeCycle);
        cycleHistoryRepository.flush();

        previousCycle.ifPresent(cycle -> {
            cycle.setStatus(CycleStatus.ACTIVE);
            cycle.setActualCycleLength(null);
            cycle.setAnomaly(false);
            cycleHistoryRepository.save(cycle);
        });
    }

    // Removes the active cycle's period end and period length
    public CycleHistory clearPeriodEnd(Long id) {

        CycleHistory activeCycle = getActiveCycleForCorrection(id, "Clearing a period end");

        activeCycle.setActualEndDate(null);
        activeCycle.setActualPeriodLength(null);

        cycleHistoryRepository.save(activeCycle);

        return activeCycle;
    }

    // Records the visitor's "still late" answer to the Ghost prompt by setting
    // lateConfirmedOn to today. Answering again replaces the earlier date.
    //
    // Only the active cycle, and only while it is in the GHOST state
    public CycleHistory recordStillLate(Long id) {

        CycleHistory cycle = getCycleById(id)
                .orElseThrow(() -> new NotFoundException("Cycle " + id + " was not found."));

        if (cycle.getStatus() != CycleStatus.ACTIVE) {
            throw new ConflictException(
                    "A still-late answer can only be recorded for the active cycle.");
        }

        LocalDate today = visitorClock.today();

        PredictionState predictionState = PredictionEngine.determinePredictionState(
                cycle.getActualStartDate(),
                historicalStatisticsService.getPredictedCycleLength(),
                today
        );

        if (predictionState != PredictionState.GHOST) {
            throw new ConflictException(
                    "A still-late answer can only be recorded while the cycle is in the GHOST state.");
        }

        cycle.setLateConfirmedOn(today);

        cycleHistoryRepository.save(cycle);

        return cycle;
    }

}
