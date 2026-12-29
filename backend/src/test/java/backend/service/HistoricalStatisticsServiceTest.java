package backend.service;

import backend.model.CycleData;
import backend.model.CycleHistory;
import backend.model.CycleStatus;
import backend.repository.CycleHistoryRepository;
import backend.workspace.CurrentWorkspace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

// Unit tests for the historical statistics rules, using mocked dependencies
// so no Spring context or database is required
@ExtendWith(MockitoExtension.class)
class HistoricalStatisticsServiceTest {

    // Fallback values deliberately differ from the 28/5 defaults
    private static final int FALLBACK_CYCLE_LENGTH = 30;
    private static final int FALLBACK_PERIOD_LENGTH = 6;
    private static final Long WORKSPACE_ID = 3L;

    @Mock
    private CycleHistoryRepository cycleHistoryRepository;

    @Mock
    private CycleService cycleService;

    private HistoricalStatisticsService historicalStatisticsService;

    @BeforeEach
    void createService() {
        historicalStatisticsService = new HistoricalStatisticsService(
                cycleHistoryRepository, cycleService, workspace());
    }

    // The workspace every query in these tests must be limited to
    private static CurrentWorkspace workspace() {
        CurrentWorkspace workspace = new CurrentWorkspace();
        workspace.setId(WORKSPACE_ID);
        return workspace;
    }

    // Builds a completed cycle with the given measurements
    private CycleHistory completedCycle(int cycleNumber, Integer cycleLength,
                                        Integer periodLength, boolean anomaly) {

        CycleHistory cycle = new CycleHistory(
                cycleNumber,
                LocalDate.of(2026, 1, 1).plusDays(cycleNumber * 28L)
        );

        cycle.setStatus(CycleStatus.COMPLETED);
        cycle.setActualCycleLength(cycleLength);
        cycle.setActualPeriodLength(periodLength);
        cycle.setAnomaly(anomaly);

        return cycle;
    }

    // Builds non-anomalous completed cycles numbered 1..n from oldest to newest
    private List<CycleHistory> completedCycles(int... cycleLengths) {

        List<CycleHistory> cycles = new ArrayList<>();

        for (int i = 0; i < cycleLengths.length; i++) {
            cycles.add(completedCycle(i + 1, cycleLengths[i], 5, false));
        }

        return cycles;
    }

    // Builds non-anomalous 28-day completed cycles numbered 1..n from oldest
    // to newest, with the given period lengths
    private List<CycleHistory> completedCyclesWithPeriodLengths(int... periodLengths) {

        List<CycleHistory> cycles = new ArrayList<>();

        for (int i = 0; i < periodLengths.length; i++) {
            cycles.add(completedCycle(i + 1, 28, periodLengths[i], false));
        }

        return cycles;
    }

    // Marks the given cycles' start dates as uncertain
    private List<CycleHistory> withUncertainStarts(List<CycleHistory> cycles, int... cycleNumbers) {

        for (int cycleNumber : cycleNumbers) {
            cycles.get(cycleNumber - 1).setStartDateUncertain(true);
        }

        return cycles;
    }

    private void givenActiveCycleWithUncertainStart(int cycleNumber) {

        CycleHistory active = new CycleHistory(cycleNumber, LocalDate.of(2026, 12, 1));
        active.setStartDateUncertain(true);

        when(cycleHistoryRepository.findByWorkspaceIdAndStatus(WORKSPACE_ID, CycleStatus.ACTIVE))
                .thenReturn(Optional.of(active));
    }

    private void givenCompletedCycles(List<CycleHistory> cycles) {
        when(cycleHistoryRepository.findAllByWorkspaceIdAndStatus(WORKSPACE_ID, CycleStatus.COMPLETED))
                .thenReturn(cycles);
    }

    private void givenFallbackCycleData() {
        when(cycleService.getCycleData()).thenReturn(
                new CycleData(FALLBACK_CYCLE_LENGTH, FALLBACK_PERIOD_LENGTH, LocalDate.of(2026, 1, 1))
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void fewerThanThreeEligibleCyclesUsesFallback(int eligibleCount) {

        List<CycleHistory> cycles = new ArrayList<>();
        for (int i = 1; i <= eligibleCount; i++) {
            cycles.add(completedCycle(i, 26, 4, false));
        }

        givenCompletedCycles(cycles);
        givenFallbackCycleData();

        assertEquals(FALLBACK_CYCLE_LENGTH, historicalStatisticsService.getPredictedCycleLength());
        assertEquals(FALLBACK_PERIOD_LENGTH, historicalStatisticsService.getPredictedPeriodLength());
    }

    @Test
    void threeEligibleCyclesUseWeightedAverage() {

        // (26*1 + 28*2 + 30*3) / 6 = 172 / 6 = 28.67
        givenCompletedCycles(completedCycles(26, 28, 30));

        assertEquals(29, historicalStatisticsService.getPredictedCycleLength());
    }

    @Test
    void halfwayAverageRoundsUp() {

        // (28*1 + 28*2 + 31*3) / 6 = 177 / 6 = 29.5
        givenCompletedCycles(completedCycles(28, 28, 31));

        assertEquals(30, historicalStatisticsService.getPredictedCycleLength());
    }

    @Test
    void onlyFiveMostRecentEligibleCyclesAreUsed() {

        // Using all six would give (40*1 + 28*20) / 21 = 28.57, which rounds to 29
        givenCompletedCycles(completedCycles(40, 28, 28, 28, 28, 28));

        assertEquals(28, historicalStatisticsService.getPredictedCycleLength());
    }

    @Test
    void cyclesAreOrderedByCycleNumberRegardlessOfRepositoryOrder() {

        List<CycleHistory> cycles = completedCycles(40, 28, 28, 28, 28, 28);

        // Cycle numbers 4, 1, 6, 2, 5, 3
        List<CycleHistory> shuffled = List.of(
                cycles.get(3), cycles.get(0), cycles.get(5),
                cycles.get(1), cycles.get(4), cycles.get(2)
        );

        givenCompletedCycles(shuffled);

        assertEquals(28, historicalStatisticsService.getPredictedCycleLength());
    }

    @Test
    void anomalousCyclesAreExcluded() {

        List<CycleHistory> cycles = completedCycles(28, 28, 28);
        cycles.add(completedCycle(4, 60, 5, true));

        givenCompletedCycles(cycles);

        assertEquals(28, historicalStatisticsService.getPredictedCycleLength());
    }

    @Test
    void cycleAndPeriodLengthsAreHandledIndependently() {

        // Three cycle-length measurements but only two period-length measurements
        List<CycleHistory> cycles = List.of(
                completedCycle(1, 28, 4, false),
                completedCycle(2, 28, 4, false),
                completedCycle(3, 28, null, false)
        );

        givenCompletedCycles(cycles);
        givenFallbackCycleData();

        assertEquals(28, historicalStatisticsService.getPredictedCycleLength());
        assertEquals(FALLBACK_PERIOD_LENGTH, historicalStatisticsService.getPredictedPeriodLength());
    }

    @Test
    void missingCycleLengthsDoNotInvalidatePeriodLengthData() {

        // Three period-length measurements but only two cycle-length measurements
        List<CycleHistory> cycles = List.of(
                completedCycle(1, 28, 4, false),
                completedCycle(2, 28, 4, false),
                completedCycle(3, null, 4, false)
        );

        givenCompletedCycles(cycles);
        givenFallbackCycleData();

        assertEquals(FALLBACK_CYCLE_LENGTH, historicalStatisticsService.getPredictedCycleLength());
        assertEquals(4, historicalStatisticsService.getPredictedPeriodLength());
    }

    @Test
    void periodLengthsUseWeightedAverage() {

        // (3*1 + 5*2 + 7*3) / 6 = 34 / 6 = 5.67
        // An unweighted average would give 5
        givenCompletedCycles(completedCyclesWithPeriodLengths(3, 5, 7));

        assertEquals(6, historicalStatisticsService.getPredictedPeriodLength());
    }

    @Test
    void halfwayPeriodAverageRoundsUp() {

        // (4*1 + 4*2 + 5*3) / 6 = 27 / 6 = 4.5
        givenCompletedCycles(completedCyclesWithPeriodLengths(4, 4, 5));

        assertEquals(5, historicalStatisticsService.getPredictedPeriodLength());
    }

    @Test
    void anomalousCyclesAreExcludedFromPeriodLength() {

        List<CycleHistory> cycles = completedCyclesWithPeriodLengths(5, 5, 5);
        cycles.add(completedCycle(4, 28, 12, true));

        givenCompletedCycles(cycles);

        assertEquals(5, historicalStatisticsService.getPredictedPeriodLength());
    }

    // Uncertain start dates

    @Test
    void uncertainOwnStartHalvesCycleLengthWeight() {

        // Weights 1, 2, 1.5: (26 + 56 + 45) / 4.5 = 28.22
        // (without the uncertain start: 28.67, which rounds to 29)
        givenCompletedCycles(withUncertainStarts(completedCycles(26, 28, 30), 3));

        assertEquals(28, historicalStatisticsService.getPredictedCycleLength());
    }

    @Test
    void uncertainNextActiveStartHalvesCycleLengthWeight() {

        // Cycle 3's length ends at the active cycle 4's uncertain start
        givenCompletedCycles(completedCycles(26, 28, 30));
        givenActiveCycleWithUncertainStart(4);

        assertEquals(28, historicalStatisticsService.getPredictedCycleLength());
    }

    @Test
    void uncertainCompletedStartHalvesBothAdjacentCycleLengths() {

        // Cycle 2's uncertain start affects cycle 1's length and its own.
        // Weights 0.5, 1, 3: (20 + 28 + 84) / 4.5 = 29.33
        // (without the uncertain start: 180 / 6 = 30)
        givenCompletedCycles(withUncertainStarts(completedCycles(40, 28, 28), 2));

        assertEquals(29, historicalStatisticsService.getPredictedCycleLength());
    }

    @Test
    void uncertainOwnStartHalvesPeriodLengthWeight() {

        // Weights 1, 2, 1.5: (4 + 8 + 12) / 4.5 = 5.33
        // (without the uncertain start: 36 / 6 = 6)
        givenCompletedCycles(withUncertainStarts(completedCyclesWithPeriodLengths(4, 4, 8), 3));

        assertEquals(5, historicalStatisticsService.getPredictedPeriodLength());
    }

    @Test
    void uncertainNextStartDoesNotAffectPeriodLength() {

        givenCompletedCycles(completedCyclesWithPeriodLengths(4, 4, 8));

        // Lenient: the period-length calculation does not read the next cycle at all
        CycleHistory active = new CycleHistory(4, LocalDate.of(2026, 12, 1));
        active.setStartDateUncertain(true);
        lenient().when(cycleHistoryRepository.findByWorkspaceIdAndStatus(WORKSPACE_ID, CycleStatus.ACTIVE))
                .thenReturn(Optional.of(active));

        assertEquals(6, historicalStatisticsService.getPredictedPeriodLength());
    }

    @Test
    void halfWeightMeasurementsCountTowardsTheMinimum() {

        // All three are half weight, so the weighted average is unchanged
        // (28.67) and the fallback of 30 is not used
        givenCompletedCycles(withUncertainStarts(completedCycles(26, 28, 30), 1, 2, 3));

        assertEquals(29, historicalStatisticsService.getPredictedCycleLength());
    }

    @Test
    void anomalousCycleIsExcludedEvenWhenItsStartIsUncertain() {

        List<CycleHistory> cycles = completedCycles(28, 28, 28);
        CycleHistory anomalous = completedCycle(4, 60, 5, true);
        anomalous.setStartDateUncertain(true);
        cycles.add(anomalous);

        givenCompletedCycles(cycles);

        assertEquals(28, historicalStatisticsService.getPredictedCycleLength());
    }
}
