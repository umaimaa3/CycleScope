package backend.prediction.service;

import backend.prediction.dto.CyclePredictionDTO;
import backend.prediction.dto.ProjectedCycleDTO;
import backend.prediction.engine.PredictionEngine;
import backend.prediction.engine.PredictionState;
import backend.service.CycleHistoryService;
import backend.service.HistoricalStatisticsService;
import backend.service.CycleService;
import backend.model.CycleData;
import backend.model.CycleHistory;
import backend.workspace.VisitorClock;

import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

// Service responsible for orchestrating the prediction workflow:
// It gathers the required data, calls the prediction engine,
// and prepares the calculated prediction for the frontend.
@Service
public class PredictionService {

    // Provides access to the user's cycle configuration
    private final CycleService cycleService;

    // Provides access to historical cycle data
    private final CycleHistoryService cycleHistoryService;

    // Provides historical statistics for prediction values
    private final HistoricalStatisticsService historicalStatisticsService;

    // Provides the visitor's date for cycle-day calculations
    private final VisitorClock visitorClock;

    // Constructor injection provides the services this prediction workflow depends on
    public PredictionService(CycleService cycleService, CycleHistoryService cycleHistoryService, HistoricalStatisticsService historicalStatisticsService, VisitorClock visitorClock) {
        this.cycleService = cycleService;
        this.cycleHistoryService = cycleHistoryService;
        this.historicalStatisticsService = historicalStatisticsService;
        this.visitorClock = visitorClock;
    }

    // Determines which confirmed period start date should be used
    // as the reference point for generating the next prediction
    private LocalDate findReferenceStartDate(
            CycleData cycleData,
            Optional<CycleHistory> currentCycle) {

        // Once an actual cycle exists, use its confirmed start date
        if (currentCycle.isPresent() &&
                currentCycle.get().getActualStartDate() != null) {

            return currentCycle.get().getActualStartDate();
        }

        // If no confirmed cycle exists yet, use the onboarding date
        return cycleData.getLastPeriod();
    }

    // Gets the cycle length used for the prediction
    private int calculatePredictedCycleLength() {
        return historicalStatisticsService.getPredictedCycleLength();
    }

    // Gets the period length used for the prediction
    private int calculatePredictedPeriodLength() {
        return historicalStatisticsService.getPredictedPeriodLength();
    }

    // Calculates the predicted start date of the next period
    // using the prediction engine's date calculation
    private LocalDate calculateNextPredictedStartDate(LocalDate referenceDate, int predictedCycleLength) {
        return PredictionEngine.calculateNextPeriod(
            referenceDate,
            predictedCycleLength
        );
    }

    // Calculates the predicted end date of the next period
    private LocalDate calculatePredictedEndDate(LocalDate predictedStartDate, int predictedPeriodLength) {
        return predictedStartDate.plusDays(predictedPeriodLength - 1);
    }

    private CyclePredictionDTO createPredictionDTO( 
        LocalDate referenceDate, 
        int predictedCycleLength,
        int predictedPeriodLength, 
        LocalDate predictedStartDate, 
        LocalDate predictedEndDate,
        LocalDate lateConfirmedOn,
        Integer loggedPeriodLength,
        LocalDate earliestNextStartDate) {

        LocalDate today = visitorClock.today();

        // Calculate the number of days since the current cycle began
        long diffDays = ChronoUnit.DAYS.between(referenceDate, today);

        // Keep the internal cycle day 0-based
        int cycleDayIndex =
                PredictionEngine.calculateCycleDayIndex(
                        (int) diffDays
                );

        // Convert the internal 0-based day into a user-facing 1-based day
        int cycleDay = cycleDayIndex + 1;

        // The logged period length once a period end has been logged
        int phasePeriodLength =
                PredictionEngine.periodLengthForPhase(
                        loggedPeriodLength,
                        predictedPeriodLength
                );

        // Determine the current cycle phase from the actual cycle day
        String phase =
                PredictionEngine.calculatePhase(
                        cycleDayIndex,
                        phasePeriodLength,
                        predictedCycleLength
                );

        // Determine whether the cycle is on time, late, or past the Ghost threshold
        PredictionState predictionState =
                PredictionEngine.determinePredictionState(
                        referenceDate,
                        predictedCycleLength,
                        today
                );

        LocalDate ghostThresholdDate =
                PredictionEngine.calculateGhostThresholdDate(
                        referenceDate,
                        predictedCycleLength
                );

        // In GHOST, a "still late" answer hides projections for one predicted
        // cycle length; outside its effect, the Ghost prompt is due
        boolean stillLateAnswerInEffect =
                predictionState == PredictionState.GHOST &&
                PredictionEngine.isStillLateAnswerInEffect(
                        lateConfirmedOn,
                        predictedCycleLength,
                        today
                );

        boolean ghostPromptDue =
                predictionState == PredictionState.GHOST && !stillLateAnswerInEffect;

        boolean projectionsHidden = stillLateAnswerInEffect;

        // Projected future cycles, each with its projected period dates
        List<ProjectedCycleDTO> projections = projectionsHidden
                ? List.of()
                : PredictionEngine.calculateProjectedStartDates(
                                referenceDate,
                                predictedCycleLength,
                                today)
                        .stream()
                        .map(startDate -> new ProjectedCycleDTO(
                                startDate,
                                calculatePredictedEndDate(startDate, predictedPeriodLength)))
                        .toList();

        // In GHOST, the cycle day and phase on the hypothetical timeline,
        // calculated from the projected cycle that contains today
        Integer projectedCycleDay = null;
        String projectedPhase = null;

        if (predictionState == PredictionState.GHOST && !projectionsHidden) {

            LocalDate ghostCycleStart =
                    PredictionEngine.calculateGhostCycleStartDate(
                            referenceDate,
                            predictedCycleLength,
                            today
                    );

            int projectedCycleDayIndex =
                    (int) ChronoUnit.DAYS.between(ghostCycleStart, today);

            projectedCycleDay = projectedCycleDayIndex + 1;

            projectedPhase =
                    PredictionEngine.calculatePhase(
                            projectedCycleDayIndex,
                            predictedPeriodLength,
                            predictedCycleLength
                    );
        }

        // Return the dynamically calculated prediction
        return new CyclePredictionDTO(
                cycleDayIndex,
                cycleDay,
                phase,
                predictedCycleLength,
                predictedPeriodLength,
                predictedStartDate,
                predictedEndDate,
                predictionState,
                predictedStartDate,
                ghostThresholdDate,
                projectedCycleDay,
                projectedPhase,
                projections,
                referenceDate,
                PredictionEngine.calculateDaysLate(
                        referenceDate,
                        predictedCycleLength,
                        today
                ),
                // Convert the 0-based ovulation day to the 1-based scale of cycleDay
                PredictionEngine.calculateOvulationDayIndex(predictedCycleLength) + 1,
                ghostPromptDue,
                projectionsHidden,
                phasePeriodLength,
                earliestNextStartDate
        );
    }

    // Main method responsible for generating or retrieving
    // the prediction presented to the frontend
    public CyclePredictionDTO generateNextPrediction() {

        // Retrieve the user's cycle configuration
        CycleData cycleData = cycleService.getCycleData();

        // Read the active cycle once; it supplies the reference start
        // and any "still late" answer
        Optional<CycleHistory> currentCycle =
                cycleHistoryService.getCurrentCycle();

        // Determine the confirmed date to use as the prediction reference
        LocalDate referenceDate =
                findReferenceStartDate(cycleData, currentCycle);

        // Determine the cycle and period lengths used for prediction
        int predictedCycleLength =
                calculatePredictedCycleLength();

        int predictedPeriodLength =
                calculatePredictedPeriodLength();

        // Calculate the predicted start date of the next period
        LocalDate predictedStartDate =
                calculateNextPredictedStartDate(
                        referenceDate,
                        predictedCycleLength
                );
        
        // Calculate the predicted end date of the next period
        LocalDate predictedEndDate =
                calculatePredictedEndDate(
                        predictedStartDate,
                        predictedPeriodLength
                );

        // Return the dynamically calculated prediction
        return createPredictionDTO(
                referenceDate,
                predictedCycleLength,
                predictedPeriodLength,
                predictedStartDate, 
                predictedEndDate,
                currentCycle.map(CycleHistory::getLateConfirmedOn).orElse(null),
                currentCycle.map(CycleHistory::getActualPeriodLength).orElse(null),
                // Same rule that CycleHistoryService uses to validate a new start
                currentCycle
                        .map(cycle -> PredictionEngine.calculateEarliestNextStartDate(
                                cycle.getActualStartDate(),
                                cycle.getActualEndDate(),
                                predictedPeriodLength))
                        .orElse(null)
        );
    }
}
