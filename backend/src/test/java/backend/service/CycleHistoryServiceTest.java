package backend.service;

import backend.exception.ConflictException;
import backend.exception.InvalidRequestException;
import backend.exception.NotFoundException;
import backend.model.CycleHistory;
import backend.model.CycleStatus;
import backend.repository.CycleHistoryRepository;
import backend.workspace.CurrentWorkspace;
import backend.workspace.VisitorClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Unit tests for recording period starts and ends, using a mocked repository
// and a fixed clock so no Spring context or database is required
@ExtendWith(MockitoExtension.class)
class CycleHistoryServiceTest {

    private static final LocalDate ACTIVE_START = LocalDate.of(2026, 10, 1);
    private static final LocalDate TODAY = LocalDate.of(2026, 10, 20);
    private static final Long CYCLE_ID = 1L;
    private static final Long WORKSPACE_ID = 3L;

    @Mock
    private CycleHistoryRepository cycleHistoryRepository;

    @Mock
    private HistoricalStatisticsService historicalStatisticsService;

    private CycleHistoryService cycleHistoryService;

    @BeforeEach
    void createService() {

        Clock fixedClock = Clock.fixed(
                TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(),
                ZoneOffset.UTC
        );

        cycleHistoryService = new CycleHistoryService(
                cycleHistoryRepository, historicalStatisticsService, new VisitorClock(fixedClock), workspace());
    }

    // The workspace every query in these tests must be limited to
    private static CurrentWorkspace workspace() {
        CurrentWorkspace workspace = new CurrentWorkspace();
        workspace.setId(WORKSPACE_ID);
        return workspace;
    }

    // Stubs an existing active cycle that is also the latest recorded cycle
    private CycleHistory givenLatestActiveCycle() {

        CycleHistory activeCycle = new CycleHistory(1, ACTIVE_START);

        when(cycleHistoryRepository.findTopByWorkspaceIdOrderByCycleNumberDesc(WORKSPACE_ID))
                .thenReturn(Optional.of(activeCycle));

        return activeCycle;
    }

    // Stubs a cycle that can be found by CYCLE_ID
    private CycleHistory givenCycleWithId(CycleStatus status) {

        CycleHistory cycle = new CycleHistory(1, ACTIVE_START);
        cycle.setStatus(status);

        when(cycleHistoryRepository.findByIdAndWorkspaceId(CYCLE_ID, WORKSPACE_ID))
                .thenReturn(Optional.of(cycle));

        return cycle;
    }

    private void givenPredictedCycleLength(int predictedCycleLength) {
        when(historicalStatisticsService.getPredictedCycleLength())
                .thenReturn(predictedCycleLength);
    }

    // Asserts that a rejected start left the existing cycle unchanged
    private void assertUnchanged(CycleHistory activeCycle) {
        assertEquals(CycleStatus.ACTIVE, activeCycle.getStatus());
        assertNull(activeCycle.getActualCycleLength());
    }

    // Period starts

    @Test
    void nullStartDateIsRejected() {

        assertThrows(InvalidRequestException.class,
                () -> cycleHistoryService.recordPeriodStart(null, false));

        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void futureStartIsRejected() {

        assertThrows(InvalidRequestException.class,
                () -> cycleHistoryService.recordPeriodStart(TODAY.plusDays(1), false));

        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void sameDayStartIsRejected() {

        CycleHistory activeCycle = givenLatestActiveCycle();

        assertThrows(InvalidRequestException.class,
                () -> cycleHistoryService.recordPeriodStart(ACTIVE_START, false));

        assertUnchanged(activeCycle);
        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void earlierStartIsRejected() {

        CycleHistory activeCycle = givenLatestActiveCycle();

        assertThrows(InvalidRequestException.class,
                () -> cycleHistoryService.recordPeriodStart(ACTIVE_START.minusDays(11), false));

        assertUnchanged(activeCycle);
        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void startAfterTheMinimumCycleLengthCompletesPreviousCycleAndCreatesNextActiveCycle() {

        CycleHistory activeCycle = givenLatestActiveCycle();

        when(cycleHistoryRepository.findByWorkspaceIdAndStatus(WORKSPACE_ID, CycleStatus.ACTIVE))
                .thenReturn(Optional.of(activeCycle));
        givenPredictedCycleLength(28);

        // 15 days after the start: the shortest allowed cycle
        CycleHistory newCycle =
                cycleHistoryService.recordPeriodStart(ACTIVE_START.plusDays(15), false);

        assertEquals(2, newCycle.getCycleNumber());
        assertEquals(ACTIVE_START.plusDays(15), newCycle.getActualStartDate());
        assertEquals(CycleStatus.ACTIVE, newCycle.getStatus());

        assertEquals(CycleStatus.COMPLETED, activeCycle.getStatus());
        assertEquals(15, activeCycle.getActualCycleLength());
        assertFalse(newCycle.isStartDateUncertain());

        assertEquals(WORKSPACE_ID, newCycle.getWorkspaceId());

        // The completion is written before the new ACTIVE cycle is inserted
        InOrder order = inOrder(cycleHistoryRepository);
        order.verify(cycleHistoryRepository).save(activeCycle);
        order.verify(cycleHistoryRepository).flush();
        order.verify(cycleHistoryRepository).save(newCycle);
    }

    @Test
    void todayIsAcceptedAsPeriodStart() {

        CycleHistory activeCycle = givenLatestActiveCycle();

        when(cycleHistoryRepository.findByWorkspaceIdAndStatus(WORKSPACE_ID, CycleStatus.ACTIVE))
                .thenReturn(Optional.of(activeCycle));
        givenPredictedCycleLength(28);

        CycleHistory newCycle = cycleHistoryService.recordPeriodStart(TODAY, false);

        assertEquals(TODAY, newCycle.getActualStartDate());
        assertEquals(19, activeCycle.getActualCycleLength());
    }

    @Test
    void firstCycleEverIsCreatedAsActiveCycleOne() {

        when(cycleHistoryRepository.findTopByWorkspaceIdOrderByCycleNumberDesc(WORKSPACE_ID))
                .thenReturn(Optional.empty());
        when(cycleHistoryRepository.findByWorkspaceIdAndStatus(WORKSPACE_ID, CycleStatus.ACTIVE))
                .thenReturn(Optional.empty());

        CycleHistory newCycle = cycleHistoryService.recordPeriodStart(ACTIVE_START, false);

        assertEquals(1, newCycle.getCycleNumber());
        assertEquals(ACTIVE_START, newCycle.getActualStartDate());
        assertEquals(CycleStatus.ACTIVE, newCycle.getStatus());

        verify(cycleHistoryRepository, times(1)).save(any());
        verify(historicalStatisticsService, never()).getPredictedCycleLength();
    }

    // Anomaly marking on completion
    //
    // The active cycle starts October 1 and the new start is October 20,
    // so the completed cycle's actual length is 19 days. With a predicted
    // length of 4, the Ghost threshold is 4 + 15 = 19 days.

    // Stubs the latest active cycle being completed by a start on TODAY
    private CycleHistory givenActiveCycleCompletedToday(int predictedCycleLength) {

        CycleHistory activeCycle = givenLatestActiveCycle();

        when(cycleHistoryRepository.findByWorkspaceIdAndStatus(WORKSPACE_ID, CycleStatus.ACTIVE))
                .thenReturn(Optional.of(activeCycle));
        givenPredictedCycleLength(predictedCycleLength);

        cycleHistoryService.recordPeriodStart(TODAY, false);

        return activeCycle;
    }

    @Test
    void completedCycleReachingGhostThresholdIsAnomalous() {

        CycleHistory completedCycle = givenActiveCycleCompletedToday(4);

        assertEquals(19, completedCycle.getActualCycleLength());
        assertTrue(completedCycle.isAnomaly());
    }

    @Test
    void completedCycleOneDayBelowGhostThresholdIsNotAnomalous() {

        // Threshold is 5 + 15 = 20 days; the cycle lasted 19
        CycleHistory completedCycle = givenActiveCycleCompletedToday(5);

        assertFalse(completedCycle.isAnomaly());
    }

    @Test
    void predictedLengthIsReadBeforeTheCycleIsCompleted() {

        CycleHistory activeCycle = givenLatestActiveCycle();

        when(cycleHistoryRepository.findByWorkspaceIdAndStatus(WORKSPACE_ID, CycleStatus.ACTIVE))
                .thenReturn(Optional.of(activeCycle));

        // Records the active cycle's status at the moment the predicted
        // length is requested
        CycleStatus[] statusWhenRead = new CycleStatus[1];
        when(historicalStatisticsService.getPredictedCycleLength())
                .thenAnswer(invocation -> {
                    statusWhenRead[0] = activeCycle.getStatus();
                    return 28;
                });

        cycleHistoryService.recordPeriodStart(TODAY, false);

        assertEquals(CycleStatus.ACTIVE, statusWhenRead[0]);
        assertEquals(CycleStatus.COMPLETED, activeCycle.getStatus());
    }

    // Period ends

    @Test
    void endForMissingCycleIsNotFound() {

        when(cycleHistoryRepository.findByIdAndWorkspaceId(CYCLE_ID, WORKSPACE_ID)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class,
                () -> cycleHistoryService.recordPeriodEnd(CYCLE_ID, ACTIVE_START));

        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void nullEndDateIsRejected() {

        givenCycleWithId(CycleStatus.ACTIVE);

        assertThrows(InvalidRequestException.class,
                () -> cycleHistoryService.recordPeriodEnd(CYCLE_ID, null));

        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void endForCompletedCycleIsConflict() {

        givenCycleWithId(CycleStatus.COMPLETED);

        assertThrows(ConflictException.class,
                () -> cycleHistoryService.recordPeriodEnd(CYCLE_ID, ACTIVE_START.plusDays(4)));

        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void endBeforeStartIsRejected() {

        givenCycleWithId(CycleStatus.ACTIVE);

        assertThrows(InvalidRequestException.class,
                () -> cycleHistoryService.recordPeriodEnd(CYCLE_ID, ACTIVE_START.minusDays(1)));

        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void futureEndIsRejected() {

        givenCycleWithId(CycleStatus.ACTIVE);

        assertThrows(InvalidRequestException.class,
                () -> cycleHistoryService.recordPeriodEnd(CYCLE_ID, TODAY.plusDays(1)));

        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void periodOfFifteenDaysIsAccepted() {

        givenCycleWithId(CycleStatus.ACTIVE);

        CycleHistory result =
                cycleHistoryService.recordPeriodEnd(CYCLE_ID, ACTIVE_START.plusDays(14));

        assertEquals(15, result.getActualPeriodLength());
    }

    @Test
    void periodLongerThanFifteenDaysIsRejected() {

        givenCycleWithId(CycleStatus.ACTIVE);

        assertThrows(InvalidRequestException.class,
                () -> cycleHistoryService.recordPeriodEnd(CYCLE_ID, ACTIVE_START.plusDays(15)));

        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void endRecordsInclusivePeriodLengthWithoutCompletingCycle() {

        CycleHistory cycle = givenCycleWithId(CycleStatus.ACTIVE);

        CycleHistory result =
                cycleHistoryService.recordPeriodEnd(CYCLE_ID, ACTIVE_START.plusDays(4));

        // October 1 through October 5 inclusive
        assertEquals(ACTIVE_START.plusDays(4), result.getActualEndDate());
        assertEquals(5, result.getActualPeriodLength());
        assertEquals(CycleStatus.ACTIVE, result.getStatus());
        assertNull(result.getActualCycleLength());

        verify(cycleHistoryRepository).save(cycle);
    }

    @Test
    void endOnStartDateGivesOneDayPeriod() {

        givenCycleWithId(CycleStatus.ACTIVE);

        CycleHistory result = cycleHistoryService.recordPeriodEnd(CYCLE_ID, ACTIVE_START);

        assertEquals(1, result.getActualPeriodLength());
    }

    // "Still late" answers. The active cycle started 19 days before TODAY,
    // so it is in GHOST when P = 4 (threshold at 19 days) and EXTENDED when P = 5

    @Test
    void stillLateForMissingCycleIsNotFound() {

        when(cycleHistoryRepository.findByIdAndWorkspaceId(CYCLE_ID, WORKSPACE_ID)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class,
                () -> cycleHistoryService.recordStillLate(CYCLE_ID));

        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void stillLateForCompletedCycleIsConflict() {

        givenCycleWithId(CycleStatus.COMPLETED);

        assertThrows(ConflictException.class,
                () -> cycleHistoryService.recordStillLate(CYCLE_ID));

        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void stillLateOutsideGhostIsConflict() {

        CycleHistory cycle = givenCycleWithId(CycleStatus.ACTIVE);
        givenPredictedCycleLength(5);

        assertThrows(ConflictException.class,
                () -> cycleHistoryService.recordStillLate(CYCLE_ID));

        assertNull(cycle.getLateConfirmedOn());
        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void stillLateInGhostRecordsTodayWithoutCompletingTheCycle() {

        CycleHistory cycle = givenCycleWithId(CycleStatus.ACTIVE);
        givenPredictedCycleLength(4);

        CycleHistory result = cycleHistoryService.recordStillLate(CYCLE_ID);

        assertEquals(TODAY, result.getLateConfirmedOn());
        assertEquals(CycleStatus.ACTIVE, result.getStatus());
        verify(cycleHistoryRepository).save(cycle);
    }

    // Uncertain start dates

    @Test
    void uncertainStartIsStoredOnTheNewCycleWithoutFlaggingTheCompletedCycle() {

        CycleHistory activeCycle = givenLatestActiveCycle();

        when(cycleHistoryRepository.findByWorkspaceIdAndStatus(WORKSPACE_ID, CycleStatus.ACTIVE))
                .thenReturn(Optional.of(activeCycle));
        givenPredictedCycleLength(28);

        CycleHistory newCycle = cycleHistoryService.recordPeriodStart(TODAY, true);

        assertTrue(newCycle.isStartDateUncertain());
        assertFalse(activeCycle.isStartDateUncertain());
        assertFalse(activeCycle.isAnomaly());
        assertEquals(CycleStatus.COMPLETED, activeCycle.getStatus());
    }

    // Undoing the latest period start

    @Test
    void undoForMissingCycleIsNotFound() {

        when(cycleHistoryRepository.findByIdAndWorkspaceId(CYCLE_ID, WORKSPACE_ID)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class,
                () -> cycleHistoryService.undoLatestPeriodStart(CYCLE_ID));

        verify(cycleHistoryRepository, never()).delete(any());
    }

    @Test
    void undoForCompletedCycleIsConflict() {

        givenCycleWithId(CycleStatus.COMPLETED);

        assertThrows(ConflictException.class,
                () -> cycleHistoryService.undoLatestPeriodStart(CYCLE_ID));

        verify(cycleHistoryRepository, never()).delete(any());
        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void undoDeletesTheActiveCycleAndReopensThePreviousCycle() {

        // Cycle 1 was completed by cycle 2's start and flagged as anomalous
        CycleHistory previous = new CycleHistory(1, ACTIVE_START.minusDays(50));
        previous.setStatus(CycleStatus.COMPLETED);
        previous.setActualCycleLength(50);
        previous.setAnomaly(true);
        previous.setActualEndDate(ACTIVE_START.minusDays(46));
        previous.setActualPeriodLength(5);
        previous.setStartDateUncertain(true);
        previous.setLateConfirmedOn(ACTIVE_START.minusDays(5));

        CycleHistory active = new CycleHistory(2, ACTIVE_START);
        when(cycleHistoryRepository.findByIdAndWorkspaceId(CYCLE_ID, WORKSPACE_ID)).thenReturn(Optional.of(active));
        when(cycleHistoryRepository.findAllByWorkspaceId(WORKSPACE_ID)).thenReturn(List.of(previous, active));

        cycleHistoryService.undoLatestPeriodStart(CYCLE_ID);

        // Values set on completion are cleared
        assertEquals(CycleStatus.ACTIVE, previous.getStatus());
        assertNull(previous.getActualCycleLength());
        assertFalse(previous.isAnomaly());

        // Visitor-entered values are kept
        assertEquals(ACTIVE_START.minusDays(46), previous.getActualEndDate());
        assertEquals(5, previous.getActualPeriodLength());
        assertTrue(previous.isStartDateUncertain());
        assertEquals(ACTIVE_START.minusDays(5), previous.getLateConfirmedOn());

        // The active cycle is deleted before the previous cycle is reopened
        InOrder order = inOrder(cycleHistoryRepository);
        order.verify(cycleHistoryRepository).delete(active);
        order.verify(cycleHistoryRepository).flush();
        order.verify(cycleHistoryRepository).save(previous);
    }

    @Test
    void undoingTheOnlyCycleLeavesNoHistory() {

        CycleHistory active = givenCycleWithId(CycleStatus.ACTIVE);
        when(cycleHistoryRepository.findAllByWorkspaceId(WORKSPACE_ID)).thenReturn(List.of(active));

        cycleHistoryService.undoLatestPeriodStart(CYCLE_ID);

        verify(cycleHistoryRepository).delete(active);
        verify(cycleHistoryRepository, never()).save(any());
    }

    // Clearing the period end

    @Test
    void clearEndForMissingCycleIsNotFound() {

        when(cycleHistoryRepository.findByIdAndWorkspaceId(CYCLE_ID, WORKSPACE_ID)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class,
                () -> cycleHistoryService.clearPeriodEnd(CYCLE_ID));

        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void clearEndForCompletedCycleIsConflict() {

        CycleHistory cycle = givenCycleWithId(CycleStatus.COMPLETED);
        cycle.setActualEndDate(ACTIVE_START.plusDays(4));

        assertThrows(ConflictException.class,
                () -> cycleHistoryService.clearPeriodEnd(CYCLE_ID));

        assertEquals(ACTIVE_START.plusDays(4), cycle.getActualEndDate());
        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void clearEndRemovesTheEndAndPeriodLengthOnly() {

        CycleHistory cycle = givenCycleWithId(CycleStatus.ACTIVE);
        cycle.setActualEndDate(ACTIVE_START.plusDays(4));
        cycle.setActualPeriodLength(5);

        CycleHistory result = cycleHistoryService.clearPeriodEnd(CYCLE_ID);

        assertNull(result.getActualEndDate());
        assertNull(result.getActualPeriodLength());
        assertEquals(ACTIVE_START, result.getActualStartDate());
        assertEquals(CycleStatus.ACTIVE, result.getStatus());
        verify(cycleHistoryRepository).save(cycle);
    }

    // A new start inside the current period, or too soon after the cycle's start

    private CycleHistory givenActiveCycleWithEnd(LocalDate end) {

        CycleHistory activeCycle = givenLatestActiveCycle();
        activeCycle.setActualEndDate(end);

        when(cycleHistoryRepository.findByWorkspaceIdAndStatus(WORKSPACE_ID, CycleStatus.ACTIVE))
                .thenReturn(Optional.of(activeCycle));

        return activeCycle;
    }

    @Test
    void startInsideThePredictedPeriodIsRejected() {

        // No end logged; the predicted period of 5 days runs Oct 1-5
        CycleHistory activeCycle = givenActiveCycleWithEnd(null);
        when(historicalStatisticsService.getPredictedPeriodLength()).thenReturn(5);

        InvalidRequestException error = assertThrows(InvalidRequestException.class,
                () -> cycleHistoryService.recordPeriodStart(ACTIVE_START.plusDays(4), false));

        assertEquals("This date is part of the current period. Log it as the period end instead.",
                error.getMessage());
        assertUnchanged(activeCycle);
        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void startInsideTheLoggedPeriodIsRejected() {

        // A logged period running past the minimum cycle length (Oct 1-17)
        CycleHistory activeCycle = givenActiveCycleWithEnd(ACTIVE_START.plusDays(16));

        InvalidRequestException error = assertThrows(InvalidRequestException.class,
                () -> cycleHistoryService.recordPeriodStart(ACTIVE_START.plusDays(16), false));

        assertEquals("This date is part of the current period. Log it as the period end instead.",
                error.getMessage());
        assertUnchanged(activeCycle);
        verify(historicalStatisticsService, never()).getPredictedPeriodLength();
    }

    @Test
    void startLessThanTheMinimumCycleLengthAfterTheCycleStartIsRejected() {

        // Period Oct 1-5; the earliest new start is Oct 16
        CycleHistory activeCycle = givenActiveCycleWithEnd(ACTIVE_START.plusDays(4));

        InvalidRequestException error = assertThrows(InvalidRequestException.class,
                () -> cycleHistoryService.recordPeriodStart(ACTIVE_START.plusDays(14), false));

        assertEquals("A new period can start at the earliest on 2026-10-16, "
                + "15 days after the current cycle's start.", error.getMessage());
        assertUnchanged(activeCycle);
        verify(cycleHistoryRepository, never()).save(any());
    }
}
