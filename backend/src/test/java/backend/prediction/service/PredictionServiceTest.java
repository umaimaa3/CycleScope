package backend.prediction.service;

import backend.model.CycleData;
import backend.model.CycleHistory;
import backend.prediction.dto.CyclePredictionDTO;
import backend.prediction.dto.ProjectedCycleDTO;
import backend.prediction.engine.PredictionState;
import backend.service.CycleHistoryService;
import backend.service.CycleService;
import backend.service.HistoricalStatisticsService;
import backend.workspace.VisitorClock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

// Unit tests for the prediction workflow, using mocked services and a
// fixed clock so results do not depend on the date the tests run
@ExtendWith(MockitoExtension.class)
class PredictionServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 10);

    @Mock
    private CycleService cycleService;

    @Mock
    private CycleHistoryService cycleHistoryService;

    @Mock
    private HistoricalStatisticsService historicalStatisticsService;

    // Creates the service with a clock fixed at the start of TODAY
    private PredictionService predictionService() {

        Clock fixedClock = Clock.fixed(
                TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(),
                ZoneOffset.UTC
        );

        return new PredictionService(
                cycleService,
                cycleHistoryService,
                historicalStatisticsService,
                new VisitorClock(fixedClock)
        );
    }

    // Stubs the onboarding configuration, which is always loaded
    private void givenCycleData(LocalDate lastPeriod) {
        when(cycleService.getCycleData())
                .thenReturn(new CycleData(28, 5, lastPeriod));
    }

    private void givenActiveCycleStartingOn(LocalDate startDate) {
        when(cycleHistoryService.getCurrentCycle())
                .thenReturn(Optional.of(new CycleHistory(1, startDate)));
    }

    private void givenActiveCycleStartingOn(LocalDate startDate, LocalDate lateConfirmedOn) {
        CycleHistory cycle = new CycleHistory(1, startDate);
        cycle.setLateConfirmedOn(lateConfirmedOn);
        when(cycleHistoryService.getCurrentCycle()).thenReturn(Optional.of(cycle));
    }

    private void givenPredictedLengths(int cycleLength, int periodLength) {
        when(historicalStatisticsService.getPredictedCycleLength())
                .thenReturn(cycleLength);
        when(historicalStatisticsService.getPredictedPeriodLength())
                .thenReturn(periodLength);
    }

    @Test
    void usesActiveCycleStartAndHistoricalLengths() {

        // Onboarding date differs from the active cycle start,
        // so the result shows which one was used
        givenCycleData(LocalDate.of(2026, 9, 1));
        givenActiveCycleStartingOn(LocalDate.of(2026, 10, 1));
        givenPredictedLengths(30, 6);

        CyclePredictionDTO prediction = predictionService().generateNextPrediction();

        assertEquals(9, prediction.getCycleDayIndex());
        assertEquals(10, prediction.getCycleDay());
        assertEquals("Follicular", prediction.getPhase());
        assertEquals(30, prediction.getCycleLength());
        assertEquals(6, prediction.getPeriodLength());
        assertEquals(LocalDate.of(2026, 10, 31), prediction.getPredictedStartDate());
        assertEquals(LocalDate.of(2026, 11, 5), prediction.getPredictedEndDate());
        assertEquals(PredictionState.NORMAL, prediction.getPredictionState());
        assertEquals(LocalDate.of(2026, 10, 31), prediction.getExpectedStartDate());
        assertEquals(LocalDate.of(2026, 11, 15), prediction.getGhostThresholdDate());

        // Three projected cycles 30 days apart, each with a 6-day period
        assertEquals(List.of(
                        new ProjectedCycleDTO(LocalDate.of(2026, 10, 31), LocalDate.of(2026, 11, 5)),
                        new ProjectedCycleDTO(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 5)),
                        new ProjectedCycleDTO(LocalDate.of(2026, 12, 30), LocalDate.of(2027, 1, 4))),
                prediction.getProjections());
        assertNull(prediction.getProjectedCycleDay());
        assertNull(prediction.getProjectedPhase());

        // Milestone 3 fields: the confirmed start, not the onboarding date
        assertEquals(LocalDate.of(2026, 10, 1), prediction.getCycleStartDate());
        assertEquals(0, prediction.getDaysLate());
        // 0-based day 16 of a 30-day cycle, returned 1-based
        assertEquals(17, prediction.getOvulationDay());
        // No period end logged: the predicted period length
        assertEquals(6, prediction.getPhasePeriodLength());
        // 15 days after the Oct 1 start, which is later than the end of its period
        assertEquals(LocalDate.of(2026, 10, 16), prediction.getEarliestNextStartDate());
        assertFalse(prediction.isGhostPromptDue());
        assertFalse(prediction.isProjectionsHidden());
    }

    @Test
    void usesOnboardingDateWhenNoActiveCycleExists() {

        givenCycleData(LocalDate.of(2026, 10, 5));
        when(cycleHistoryService.getCurrentCycle()).thenReturn(Optional.empty());
        givenPredictedLengths(28, 5);

        CyclePredictionDTO prediction = predictionService().generateNextPrediction();

        assertEquals(6, prediction.getCycleDay());
        assertEquals(LocalDate.of(2026, 11, 2), prediction.getPredictedStartDate());
        assertEquals(LocalDate.of(2026, 10, 5), prediction.getCycleStartDate());
        // No logged cycle: any past date can be logged as a start
        assertNull(prediction.getEarliestNextStartDate());
    }

    @Test
    void cycleStartDateIsCycleDayOne() {

        givenCycleData(LocalDate.of(2026, 9, 1));
        givenActiveCycleStartingOn(TODAY);
        givenPredictedLengths(28, 5);

        CyclePredictionDTO prediction = predictionService().generateNextPrediction();

        assertEquals(0, prediction.getCycleDayIndex());
        assertEquals(1, prediction.getCycleDay());
        assertEquals("Menstrual", prediction.getPhase());

        // A newly recorded start replaces any earlier (for example Ghost)
        // timeline: predictions are recalculated from the new active cycle
        assertEquals(PredictionState.NORMAL, prediction.getPredictionState());
        assertEquals(TODAY.plusDays(28), prediction.getProjections().get(0).startDate());
        assertNull(prediction.getProjectedCycleDay());
    }

    @Test
    void lateCycleDayKeepsIncreasingWithoutWrapping() {

        // 39 days after the start of a 28-day cycle
        givenCycleData(LocalDate.of(2026, 8, 1));
        givenActiveCycleStartingOn(LocalDate.of(2026, 9, 1));
        givenPredictedLengths(28, 5);

        CyclePredictionDTO prediction = predictionService().generateNextPrediction();

        assertEquals(40, prediction.getCycleDay());
        assertEquals("Luteal", prediction.getPhase());
        assertEquals(LocalDate.of(2026, 9, 29), prediction.getPredictedStartDate());
        assertEquals(PredictionState.EXTENDED, prediction.getPredictionState());
        assertEquals(LocalDate.of(2026, 9, 29), prediction.getExpectedStartDate());
        assertEquals(LocalDate.of(2026, 10, 14), prediction.getGhostThresholdDate());
        assertEquals(11, prediction.getDaysLate());

        // While late, the next projected period starts today
        assertEquals(3, prediction.getProjections().size());
        assertEquals(new ProjectedCycleDTO(TODAY, TODAY.plusDays(4)),
                prediction.getProjections().get(0));
        assertNull(prediction.getProjectedCycleDay());
        assertNull(prediction.getProjectedPhase());
    }

    @Test
    void expectedDateItselfIsNormal() {

        // 28 days after the start of a 28-day cycle: the period is due today
        givenCycleData(LocalDate.of(2026, 8, 1));
        givenActiveCycleStartingOn(TODAY.minusDays(28));
        givenPredictedLengths(28, 5);

        CyclePredictionDTO prediction = predictionService().generateNextPrediction();

        assertEquals(TODAY, prediction.getExpectedStartDate());
        assertEquals(PredictionState.NORMAL, prediction.getPredictionState());
        assertEquals(0, prediction.getDaysLate());
    }

    @Test
    void cycleIsGhostOnTheThresholdDateAndKeepsActualDayAndPhase() {

        // 43 days after the start of a 28-day cycle: the Ghost threshold
        givenCycleData(LocalDate.of(2026, 8, 1));
        givenActiveCycleStartingOn(TODAY.minusDays(43));
        givenPredictedLengths(28, 5);

        CyclePredictionDTO prediction = predictionService().generateNextPrediction();

        assertEquals(PredictionState.GHOST, prediction.getPredictionState());
        assertEquals(TODAY, prediction.getGhostThresholdDate());
        assertEquals(44, prediction.getCycleDay());
        assertEquals("Luteal", prediction.getPhase());
        assertEquals(TODAY.minusDays(15), prediction.getPredictedStartDate());
        assertEquals(15, prediction.getDaysLate());

        // The Ghost timeline starts at the virtual pivot, 15 days ago
        assertEquals(16, prediction.getProjectedCycleDay());
        assertEquals("Luteal", prediction.getProjectedPhase());
        assertEquals(4, prediction.getProjections().size());
        assertEquals(new ProjectedCycleDTO(TODAY.minusDays(15), TODAY.minusDays(11)),
                prediction.getProjections().get(0));
        assertEquals(TODAY.plusDays(13), prediction.getProjections().get(1).startDate());
    }

    @Test
    void projectedCycleDayRestartsOnEachProjectedStart() {

        // 56 days after the start of a 28-day cycle: the pivot was 28 days
        // ago, so a new projected Ghost cycle starts today
        givenCycleData(LocalDate.of(2026, 8, 1));
        givenActiveCycleStartingOn(TODAY.minusDays(56));
        givenPredictedLengths(28, 5);

        CyclePredictionDTO prediction = predictionService().generateNextPrediction();

        assertEquals(57, prediction.getCycleDay());
        assertEquals("Luteal", prediction.getPhase());
        assertEquals(1, prediction.getProjectedCycleDay());
        assertEquals("Menstrual", prediction.getProjectedPhase());
        assertEquals(TODAY, prediction.getProjections().get(0).startDate());
    }

    @Test
    void stateRulesApplyToOnboardingDateWhenNoActiveCycleExists() {

        // An onboarding date 50 days ago, with no cycle history
        givenCycleData(TODAY.minusDays(50));
        when(cycleHistoryService.getCurrentCycle()).thenReturn(Optional.empty());
        givenPredictedLengths(28, 5);

        CyclePredictionDTO prediction = predictionService().generateNextPrediction();

        assertEquals(PredictionState.GHOST, prediction.getPredictionState());
        assertEquals(TODAY.minusDays(22), prediction.getExpectedStartDate());
    }

    @Test
    void predictionOnlyReadsCycleHistory() {

        // Even in GHOST, generating a prediction must not change any cycle
        givenCycleData(LocalDate.of(2026, 8, 1));
        givenActiveCycleStartingOn(TODAY.minusDays(60));
        givenPredictedLengths(28, 5);

        predictionService().generateNextPrediction();

        verify(cycleHistoryService).getCurrentCycle();
        verifyNoMoreInteractions(cycleHistoryService);
    }

    // "Still late" answer. The cycle started 50 days ago with P = 28, so it is
    // in GHOST: expected date 22 days ago, threshold 7 days ago

    @Test
    void ghostPromptIsDueInGhostWithoutAnAnswer() {

        givenCycleData(LocalDate.of(2026, 8, 1));
        givenActiveCycleStartingOn(TODAY.minusDays(50), null);
        givenPredictedLengths(28, 5);

        CyclePredictionDTO prediction = predictionService().generateNextPrediction();

        assertEquals(PredictionState.GHOST, prediction.getPredictionState());
        assertTrue(prediction.isGhostPromptDue());
        assertFalse(prediction.isProjectionsHidden());
        assertEquals(4, prediction.getProjections().size());
    }

    @Test
    void stillLateAnswerHidesProjectionsUntilOnePredictedCycleLengthHasPassed() {

        givenCycleData(LocalDate.of(2026, 8, 1));
        // Answered 27 days ago: the last day the answer is in effect
        givenActiveCycleStartingOn(TODAY.minusDays(50), TODAY.minusDays(27));
        givenPredictedLengths(28, 5);

        CyclePredictionDTO prediction = predictionService().generateNextPrediction();

        assertEquals(PredictionState.GHOST, prediction.getPredictionState());
        assertFalse(prediction.isGhostPromptDue());
        assertTrue(prediction.isProjectionsHidden());
        assertTrue(prediction.getProjections().isEmpty());
        assertNull(prediction.getProjectedCycleDay());
        assertNull(prediction.getProjectedPhase());

        // Confirmed information is unchanged
        assertEquals(51, prediction.getCycleDay());
        assertEquals("Luteal", prediction.getPhase());
        assertEquals(22, prediction.getDaysLate());
    }

    @Test
    void ghostPromptReturnsOnePredictedCycleLengthAfterTheAnswer() {

        givenCycleData(LocalDate.of(2026, 8, 1));
        givenActiveCycleStartingOn(TODAY.minusDays(50), TODAY.minusDays(28));
        givenPredictedLengths(28, 5);

        CyclePredictionDTO prediction = predictionService().generateNextPrediction();

        assertTrue(prediction.isGhostPromptDue());
        assertFalse(prediction.isProjectionsHidden());
        assertEquals(4, prediction.getProjections().size());
        assertEquals(23, prediction.getProjectedCycleDay());
    }

    @Test
    void stillLateAnswerHasNoEffectOutsideGhost() {

        // 30 days into a 28-day cycle: EXTENDED
        givenCycleData(LocalDate.of(2026, 8, 1));
        givenActiveCycleStartingOn(TODAY.minusDays(30), TODAY);
        givenPredictedLengths(28, 5);

        CyclePredictionDTO prediction = predictionService().generateNextPrediction();

        assertEquals(PredictionState.EXTENDED, prediction.getPredictionState());
        assertFalse(prediction.isGhostPromptDue());
        assertFalse(prediction.isProjectionsHidden());
        assertEquals(3, prediction.getProjections().size());
    }

    @Test
    void loggedPeriodLengthIsUsedForTheCurrentPhaseButNotForProjections() {

        // Day 4 of the cycle, with a logged 3-day period and a predicted 5-day period
        CycleHistory cycle = new CycleHistory(1, TODAY.minusDays(3));
        cycle.setActualEndDate(TODAY.minusDays(1));
        cycle.setActualPeriodLength(3);
        givenCycleData(LocalDate.of(2026, 8, 1));
        when(cycleHistoryService.getCurrentCycle()).thenReturn(Optional.of(cycle));
        givenPredictedLengths(28, 5);

        CyclePredictionDTO prediction = predictionService().generateNextPrediction();

        assertEquals(4, prediction.getCycleDay());
        assertEquals("Follicular", prediction.getPhase());
        assertEquals(3, prediction.getPhasePeriodLength());

        // Future cycles still use the predicted period length
        assertEquals(5, prediction.getPeriodLength());
        assertEquals(new ProjectedCycleDTO(TODAY.plusDays(25), TODAY.plusDays(29)),
                prediction.getProjections().get(0));
    }
}
