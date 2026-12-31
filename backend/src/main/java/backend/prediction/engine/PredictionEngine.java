package backend.prediction.engine;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

// Contains the core calculation logic used by CycleScope's prediction system
// This class does not access the database or manage application state
public class PredictionEngine {

    // Number of future projected cycles returned with every prediction
    public static final int FUTURE_PROJECTION_COUNT = 3;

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

    // Calculates the start of the projected Ghost cycle that contains today.
    // The Ghost timeline begins at the virtual pivot (start + predicted length)
    // and repeats every predicted cycle length. Only meaningful in GHOST,
    // when today is at least 15 days after the pivot.
    public static LocalDate calculateGhostCycleStartDate(
            LocalDate referenceStartDate,
            int predictedCycleLength,
            LocalDate today) {

        LocalDate virtualPivot = calculateNextPeriod(referenceStartDate, predictedCycleLength);

        long daysSincePivot = ChronoUnit.DAYS.between(virtualPivot, today);
        long completedGhostCycles = daysSincePivot / predictedCycleLength;

        return virtualPivot.plusDays(completedGhostCycles * predictedCycleLength);
    }

    // Calculates the start dates of the projected cycles returned with a prediction:
    // - NORMAL: the expected date, then every predicted cycle length (3 cycles)
    // - EXTENDED: today, so the projection moves forward one day at a time
    //   while the period is late, then every predicted cycle length (3 cycles)
    // - GHOST: the projected Ghost cycle containing today, followed by the
    //   next 3 projected cycles (4 cycles)
    public static List<LocalDate> calculateProjectedStartDates(
            LocalDate referenceStartDate,
            int predictedCycleLength,
            LocalDate today) {

        PredictionState state =
                determinePredictionState(referenceStartDate, predictedCycleLength, today);

        LocalDate firstStart;
        int count = FUTURE_PROJECTION_COUNT;

        switch (state) {
            case NORMAL -> firstStart = calculateNextPeriod(referenceStartDate, predictedCycleLength);
            case EXTENDED -> firstStart = today;
            default -> {
                firstStart = calculateGhostCycleStartDate(referenceStartDate, predictedCycleLength, today);
                count++;
            }
        }

        List<LocalDate> startDates = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            startDates.add(firstStart.plusDays((long) i * predictedCycleLength));
        }

        return startDates;
    }

    // Calculates the 0-based cycle-day index from the number of days
    // since the confirmed cycle start.
    // Cycle days are not wrapped when a cycle becomes late.
    public static int calculateCycleDayIndex(int diffDays) {
        return diffDays;
    }

    // A "still late" answer is in effect for one predicted cycle length after it
    // was given. From lateConfirmedOn + P onwards the Ghost prompt is shown again
    public static boolean isStillLateAnswerInEffect(
            LocalDate lateConfirmedOn,
            int predictedCycleLength,
            LocalDate today) {

        return lateConfirmedOn != null &&
                today.isBefore(lateConfirmedOn.plusDays(predictedCycleLength));
    }

    // Shortest allowed actual cycle length, matching the setup page's minimum
    public static final int MINIMUM_CYCLE_LENGTH = 15;

    // Longest allowed period length, for the setup page and for logged periods
    public static final int MAXIMUM_PERIOD_LENGTH = 15;

    // Last day of the active cycle's current period: the logged end, or the
    // start plus the predicted period length when no end is logged
    public static LocalDate calculateCurrentPeriodEndDate(
            LocalDate cycleStartDate,
            LocalDate loggedEndDate,
            int predictedPeriodLength) {

        return loggedEndDate != null
                ? loggedEndDate
                : cycleStartDate.plusDays(predictedPeriodLength - 1);
    }

    // Earliest date a new period start may be logged: after the current
    // period, and at least MINIMUM_CYCLE_LENGTH days after the cycle's start
    public static LocalDate calculateEarliestNextStartDate(
            LocalDate cycleStartDate,
            LocalDate loggedEndDate,
            int predictedPeriodLength) {

        LocalDate afterPeriod = calculateCurrentPeriodEndDate(
                cycleStartDate, loggedEndDate, predictedPeriodLength).plusDays(1);
        LocalDate minimumCycleEnd = cycleStartDate.plusDays(MINIMUM_CYCLE_LENGTH);

        return afterPeriod.isAfter(minimumCycleEnd) ? afterPeriod : minimumCycleEnd;
    }

    // The period length used for a confirmed cycle's phases: the logged period
    // length once an end has been logged, otherwise the predicted period length.
    // Projected cycles always use the predicted period length
    public static int periodLengthForPhase(Integer loggedPeriodLength, int predictedPeriodLength) {
        return loggedPeriodLength != null ? loggedPeriodLength : predictedPeriodLength;
    }

    // Estimates the 0-based ovulation day as 14 days before the expected
    // next period, while enforcing a minimum cycle-day position of 10
    public static int calculateOvulationDayIndex(int cycleLength) {
        return Math.max(cycleLength - 14, 10);
    }

    // Number of days after the expected period date, or 0 when the period is not late
    public static int calculateDaysLate(
            LocalDate referenceStartDate,
            int predictedCycleLength,
            LocalDate today) {

        LocalDate expectedDate = calculateNextPeriod(referenceStartDate, predictedCycleLength);
        long daysLate = ChronoUnit.DAYS.between(expectedDate, today);

        return (int) Math.max(daysLate, 0);
    }

    // Determines the menstrual cycle phase from the 0-based cycle day
    public static String calculatePhase(int cycleDay, int periodLength, int cycleLength) {

        int ovulationDay = calculateOvulationDayIndex(cycleLength);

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
