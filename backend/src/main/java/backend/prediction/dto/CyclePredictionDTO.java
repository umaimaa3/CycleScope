package backend.prediction.dto;

import backend.prediction.engine.PredictionState;

import java.time.LocalDate;
import java.util.List;

// Response DTO containing the calculated cycle information sent to the frontend
public class CyclePredictionDTO {

    // 0-based cycle day used internally by the prediction logic
    private int cycleDayIndex; 

    // 1-based cycle day displayed to the user
    private int cycleDay;     
    
    // Current cycle phase
    private String phase;

    // Cycle length used for this prediction
    private int cycleLength;

    // Period length used for this prediction
    private int periodLength;

    // Predicted date when the next period will begin
    private LocalDate predictedStartDate;

    // Predicted date when the next period will end
    private LocalDate predictedEndDate;

    // NORMAL, EXTENDED, or GHOST; derived on every request and never stored
    private PredictionState predictionState;

    // Cycle start plus predicted cycle length. Same date as predictedStartDate;
    // it stays fixed even after it has passed
    private LocalDate expectedStartDate;

    // First date on which the cycle is in the GHOST state
    private LocalDate ghostThresholdDate;

    // 1-based cycle day on the hypothetical Ghost timeline; null outside GHOST.
    // Kept separate from the actual cycleDay
    private Integer projectedCycleDay;

    // Phase on the hypothetical Ghost timeline; null outside GHOST
    private String projectedPhase;

    // Hypothetical future cycles; never stored as cycle history
    private List<ProjectedCycleDTO> projections;

    // Confirmed start of the active cycle, or CycleData.lastPeriod with no history
    private LocalDate cycleStartDate;

    // Days after the expected period date; 0 when the period is not late
    private int daysLate;

    // 1-based estimated ovulation day, on the same scale as cycleDay
    private int ovulationDay;

    // Period length used for the actual cycle's phase: the logged period length
    // once a period end is logged, otherwise the predicted periodLength
    private int phasePeriodLength;

    // Earliest date a new period start may be logged for the active cycle;
    // null when no cycle has been logged
    private LocalDate earliestNextStartDate;

    // True in GHOST when the visitor should be asked whether the period has
    // started or is still late
    private boolean ghostPromptDue;

    // True while a "still late" answer is in effect: projections are empty
    // and the projected cycle day and phase are null
    private boolean projectionsHidden;

    public CyclePredictionDTO() {
    }
    
    // Creates a prediction response containing all calculated cycle information
    public CyclePredictionDTO(int cycleDayIndex, int cycleDay, String phase, int cycleLength, 
        int periodLength, LocalDate predictedStartDate, LocalDate predictedEndDate,
        PredictionState predictionState, LocalDate expectedStartDate, LocalDate ghostThresholdDate,
        Integer projectedCycleDay, String projectedPhase, List<ProjectedCycleDTO> projections,
        LocalDate cycleStartDate, int daysLate, int ovulationDay,
        boolean ghostPromptDue, boolean projectionsHidden, int phasePeriodLength,
        LocalDate earliestNextStartDate) {

        this.cycleDayIndex = cycleDayIndex;
        this.cycleDay = cycleDay;
        this.phase = phase;
        this.cycleLength = cycleLength;
        this.periodLength = periodLength;
        this.predictedStartDate = predictedStartDate;
        this.predictedEndDate = predictedEndDate;
        this.predictionState = predictionState;
        this.expectedStartDate = expectedStartDate;
        this.ghostThresholdDate = ghostThresholdDate;
        this.projectedCycleDay = projectedCycleDay;
        this.projectedPhase = projectedPhase;
        this.projections = projections;
        this.cycleStartDate = cycleStartDate;
        this.daysLate = daysLate;
        this.ovulationDay = ovulationDay;
        this.ghostPromptDue = ghostPromptDue;
        this.projectionsHidden = projectionsHidden;
        this.phasePeriodLength = phasePeriodLength;
        this.earliestNextStartDate = earliestNextStartDate;
    }

    public int getCycleDayIndex() { return cycleDayIndex; }
    public int getCycleDay() { return cycleDay; }
    public String getPhase() { return phase; }
    public int getCycleLength() { return cycleLength; }
    public int getPeriodLength() { return periodLength; }
    public LocalDate getPredictedStartDate() { return predictedStartDate; }
    public LocalDate getPredictedEndDate() { return predictedEndDate; }
    public PredictionState getPredictionState() { return predictionState; }
    public LocalDate getExpectedStartDate() { return expectedStartDate; }
    public LocalDate getGhostThresholdDate() { return ghostThresholdDate; }
    public Integer getProjectedCycleDay() { return projectedCycleDay; }
    public String getProjectedPhase() { return projectedPhase; }
    public List<ProjectedCycleDTO> getProjections() { return projections; }
    public LocalDate getCycleStartDate() { return cycleStartDate; }
    public int getDaysLate() { return daysLate; }
    public int getOvulationDay() { return ovulationDay; }
    public boolean isGhostPromptDue() { return ghostPromptDue; }
    public boolean isProjectionsHidden() { return projectionsHidden; }
    public int getPhasePeriodLength() { return phasePeriodLength; }
    public LocalDate getEarliestNextStartDate() { return earliestNextStartDate; }
}
