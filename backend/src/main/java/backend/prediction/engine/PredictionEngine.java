package backend.prediction.engine;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

// Contains the core calculation logic used by CycleScope's prediction system
// This class does not access the database or manage application state
public class PredictionEngine {

    // Days after the expected period date at which a cycle enters GHOST.
    // A product rule, not a medical definition.
    public static final int GHOST_EXTENSION_DAYS = 15;

    // Returns true when a number of days since a cycle's start has reached
    // the Ghost threshold (predicted cycle length plus the Ghost extension).
    // Used both for the GHOST state (with the days elapsed so far) and for
    // anomaly marking (with a completed cycle's actual length), so the two
    // always use the same comparison.
    public static boolean reachesGhostThreshold(long daysSinceStart, int predictedCycleLength) {
        return daysSinceStart >= predictedCycleLength + GHOST_EXTENSION_DAYS;
    }

    // Calculates the first date on which a cycle is in the GHOST state:
    // the expected period date plus the Ghost extension
    public static LocalDate calculateGhostThresholdDate(LocalDate referenceStartDate, int predictedCycleLength) {
        return referenceStartDate.plusDays(predictedCycleLength + GHOST_EXTENSION_DAYS);
    }

    // Determines the prediction state of a cycle on a given day.
    // The expected period date (start + predicted length) is still NORMAL;
    // the cycle counts as late from the following day.
    public static PredictionState determinePredictionState(
            LocalDate referenceStartDate,
            int predictedCycleLength,
            LocalDate today) {

        long daysSinceStart = ChronoUnit.DAYS.between(referenceStartDate, today);

        if (reachesGhostThreshold(daysSinceStart, predictedCycleLength)) {
            return PredictionState.GHOST;
        }

        if (daysSinceStart > predictedCycleLength) {
            return PredictionState.EXTENDED;
        }

        return PredictionState.NORMAL;
    }

    // Calculates the 0-based cycle-day index from the number of days
    // since the confirmed cycle start.
    // Cycle days are not wrapped when a cycle becomes late.
    public static int calculateCycleDayIndex(int diffDays) {
        return diffDays;
    }

    // Determines the menstrual cycle phase from the 0-based cycle day
    public static String calculatePhase(int cycleDay, int periodLength, int cycleLength) {

        // Estimate ovulation as 14 days before the expected next period
        // while enforcing a minimum cycle-day position of 10
        int ovulationDay = Math.max(cycleLength - 14, 10);

        // Days before the end of the user's period are classified as menstrual
        if (cycleDay < periodLength) {
            return "Menstrual";
        
        // Days after menstruation but before ovulation are follicular
        } else if (cycleDay < ovulationDay) {
            return "Follicular";

        // The estimated ovulation day is classified separately
        } else if (cycleDay == ovulationDay) {
            return "Ovulation";
        
        // Remaining days are classified as luteal
        } else {
            return "Luteal";
        }
    }

    // Calculates the predicted start date of the next period
    // by adding the expected cycle length to the reference start date
    public static LocalDate calculateNextPeriod(LocalDate referenceStartDate, int cycleLength) {
        return referenceStartDate.plusDays(cycleLength);
    }
}
