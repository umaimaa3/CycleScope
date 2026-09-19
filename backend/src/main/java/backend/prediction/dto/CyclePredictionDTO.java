package backend.prediction.dto;

import java.time.LocalDate;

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

    public CyclePredictionDTO() {
    }
    
    // Creates a prediction response containing all calculated cycle information
    public CyclePredictionDTO(int cycleDayIndex, int cycleDay, String phase, int cycleLength, 
        int periodLength, LocalDate predictedStartDate, LocalDate predictedEndDate) {

        this.cycleDayIndex = cycleDayIndex;
        this.cycleDay = cycleDay;
        this.phase = phase;
        this.cycleLength = cycleLength;
        this.periodLength = periodLength;
        this.predictedStartDate = predictedStartDate;
        this.predictedEndDate = predictedEndDate;
    }

    public int getCycleDayIndex() { return cycleDayIndex; }
    public int getCycleDay() { return cycleDay; }
    public String getPhase() { return phase; }
    public int getCycleLength() { return cycleLength; }
    public int getPeriodLength() { return periodLength; }
    public LocalDate getPredictedStartDate() { return predictedStartDate; }
    public LocalDate getPredictedEndDate() { return predictedEndDate; }
}
