package backend.prediction.engine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Unit tests for the pure prediction calculations
class PredictionEngineTest {

    private static final LocalDate START = LocalDate.of(2026, 1, 1);

    // Each boundary from TESTING.md Section 5, for two predicted lengths
    // so the boundaries are shown to move with the predicted length.
    // daysSinceStart is the 0-based number of days from the start to today.
    @ParameterizedTest(name = "P={0}, day index {1} -> {2}")
    @CsvSource({
            // P = 28: expected date is day index 28, threshold is 43
            "28, 0,   NORMAL",
            "28, 27,  NORMAL",
            "28, 28,  NORMAL",
            "28, 29,  EXTENDED",
            "28, 42,  EXTENDED",
            "28, 43,  GHOST",
            "28, 100, GHOST",
            // P = 35: expected date is day index 35, threshold is 50
            "35, 0,   NORMAL",
            "35, 34,  NORMAL",
            "35, 35,  NORMAL",
            "35, 36,  EXTENDED",
            "35, 49,  EXTENDED",
            "35, 50,  GHOST",
            "35, 100, GHOST"
    })
    void determinesPredictionStateAtEachBoundary(
            int predictedCycleLength, int daysSinceStart, PredictionState expected) {

        LocalDate today = START.plusDays(daysSinceStart);

        assertEquals(expected,
                PredictionEngine.determinePredictionState(START, predictedCycleLength, today));
    }

    // Example from PROJECT_SPEC.md Section 4, using calendar dates:
    // a 28-day prediction starting Jan 1 is expected on Jan 29,
    // late from Jan 30, and Ghost from Feb 13
    @Test
    void matchesSpecExampleDates() {

        assertEquals(PredictionState.NORMAL,
                PredictionEngine.determinePredictionState(START, 28, LocalDate.of(2026, 1, 29)));
        assertEquals(PredictionState.EXTENDED,
                PredictionEngine.determinePredictionState(START, 28, LocalDate.of(2026, 1, 30)));
        assertEquals(PredictionState.EXTENDED,
                PredictionEngine.determinePredictionState(START, 28, LocalDate.of(2026, 2, 12)));
        assertEquals(PredictionState.GHOST,
                PredictionEngine.determinePredictionState(START, 28, LocalDate.of(2026, 2, 13)));
    }

    @Test
    void ghostThresholdDateIsExpectedDatePlusExtension() {

        assertEquals(LocalDate.of(2026, 2, 13),
                PredictionEngine.calculateGhostThresholdDate(START, 28));
    }

    // Projections, with a 28-day prediction starting Jan 1:
    // expected date Jan 29, Ghost threshold Feb 13, virtual pivot Jan 29

    private static List<LocalDate> projectedStartsOn(LocalDate today) {
        return PredictionEngine.calculateProjectedStartDates(START, 28, today);
    }

    private static LocalDate date(int month, int day) {
        return LocalDate.of(2026, month, day);
    }

    @Test
    void normalProjectsThreeCyclesFromTheExpectedDate() {

        assertEquals(List.of(date(1, 29), date(2, 26), date(3, 26)),
                projectedStartsOn(date(1, 10)));
    }

    @Test
    void normalOnTheExpectedDateProjectsFromToday() {

        assertEquals(List.of(date(1, 29), date(2, 26), date(3, 26)),
                projectedStartsOn(date(1, 29)));
    }

    @Test
    void extendedProjectionMovesForwardOneDayAtATime() {

        assertEquals(List.of(date(1, 30), date(2, 27), date(3, 27)),
                projectedStartsOn(date(1, 30)));
        assertEquals(List.of(date(1, 31), date(2, 28), date(3, 28)),
                projectedStartsOn(date(1, 31)));

        // Last EXTENDED day
        assertEquals(List.of(date(2, 12), date(3, 12), date(4, 9)),
                projectedStartsOn(date(2, 12)));
    }

    @Test
    void ghostProjectsFromTheVirtualPivotOnTheThresholdDate() {

        // The pivot cycle contains today, followed by 3 future cycles
        assertEquals(List.of(date(1, 29), date(2, 26), date(3, 26), date(4, 23)),
                projectedStartsOn(date(2, 13)));
    }

    @Test
    void ghostLeavesOutEarlierProjectedCycles() {

        // Example from the Milestone 2 discussion: on Mar 30, the projected
        // cycles starting Jan 29 and Feb 26 are left out
        assertEquals(List.of(date(3, 26), date(4, 23), date(5, 21), date(6, 18)),
                projectedStartsOn(date(3, 30)));
    }

    @Test
    void ghostCycleContainingTodayChangesOnEachProjectedStart() {

        assertEquals(date(1, 29),
                PredictionEngine.calculateGhostCycleStartDate(START, 28, date(2, 25)));
        assertEquals(date(2, 26),
                PredictionEngine.calculateGhostCycleStartDate(START, 28, date(2, 26)));
    }

    // The same comparison is used for anomaly marking of completed cycles
    @Test
    void ghostThresholdIsReachedAtPredictedLengthPlusExtension() {

        assertFalse(PredictionEngine.reachesGhostThreshold(42, 28));
        assertTrue(PredictionEngine.reachesGhostThreshold(43, 28));
        assertTrue(PredictionEngine.reachesGhostThreshold(44, 28));
    }

    @Test
    void daysLateIsZeroUntilTheDayAfterTheExpectedDate() {

        // Expected date: START + 28
        assertEquals(0, PredictionEngine.calculateDaysLate(START, 28, START.plusDays(10)));
        assertEquals(0, PredictionEngine.calculateDaysLate(START, 28, START.plusDays(28)));
        assertEquals(1, PredictionEngine.calculateDaysLate(START, 28, START.plusDays(29)));
        assertEquals(15, PredictionEngine.calculateDaysLate(START, 28, START.plusDays(43)));
    }

    @Test
    void ovulationDayIsFourteenDaysBeforeTheNextPeriodWithAMinimumOfTen() {

        assertEquals(14, PredictionEngine.calculateOvulationDayIndex(28));
        assertEquals(21, PredictionEngine.calculateOvulationDayIndex(35));
        assertEquals(10, PredictionEngine.calculateOvulationDayIndex(24));
        assertEquals(10, PredictionEngine.calculateOvulationDayIndex(20));

        // The phase calculation uses the same day
        assertEquals("Ovulation", PredictionEngine.calculatePhase(10, 5, 20));
    }

    @Test
    void stillLateAnswerIsInEffectForOnePredictedCycleLength() {

        LocalDate answeredOn = date(3, 1);

        assertTrue(PredictionEngine.isStillLateAnswerInEffect(answeredOn, 28, answeredOn));
        assertTrue(PredictionEngine.isStillLateAnswerInEffect(answeredOn, 28, answeredOn.plusDays(27)));
        assertFalse(PredictionEngine.isStillLateAnswerInEffect(answeredOn, 28, answeredOn.plusDays(28)));
        assertFalse(PredictionEngine.isStillLateAnswerInEffect(null, 28, answeredOn));
    }

    @Test
    void currentPeriodEndIsTheLoggedEndOrThePredictedPeriod() {

        assertEquals(date(1, 7), PredictionEngine.calculateCurrentPeriodEndDate(START, date(1, 7), 5));
        // Predicted 5-day period from Jan 1
        assertEquals(date(1, 5), PredictionEngine.calculateCurrentPeriodEndDate(START, null, 5));
    }

    @Test
    void earliestNextStartIsAfterThePeriodAndTheMinimumCycleLength() {

        // Usually the minimum cycle length decides: Jan 1 + 15
        assertEquals(date(1, 16), PredictionEngine.calculateEarliestNextStartDate(START, null, 5));
        // A logged period running past it moves the earliest start to the next day
        assertEquals(date(1, 21), PredictionEngine.calculateEarliestNextStartDate(START, date(1, 20), 5));
    }
}
