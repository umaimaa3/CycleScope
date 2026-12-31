package backend.pattern;

import backend.dto.EnergyLogResponse;
import backend.model.CycleHistory;
import backend.model.CycleStatus;
import backend.service.CycleHistoryService;
import backend.service.EnergyLogService;
import backend.service.HistoricalStatisticsService;
import backend.service.SymptomLogService;
import backend.workspace.VisitorClock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

// Checks which cycles are used, with one rating on day 1 and one on day 20 of each
@ExtendWith(MockitoExtension.class)
class PatternServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 10);

    @Mock
    private CycleHistoryService cycleHistoryService;

    @Mock
    private HistoricalStatisticsService historicalStatisticsService;

    @Mock
    private EnergyLogService energyLogService;

    @Mock
    private SymptomLogService symptomLogService;

    private final List<CycleHistory> history = new ArrayList<>();

    private CycleHistory addCycle(LocalDate start, CycleStatus status) {
        CycleHistory cycle = new CycleHistory(history.size() + 1, start);
        cycle.setStatus(status);
        cycle.setActualCycleLength(status == CycleStatus.COMPLETED ? 28 : null);
        history.add(cycle);
        return cycle;
    }

    private CyclePatterns findPatterns() {

        when(cycleHistoryService.getAllCycles()).thenReturn(history);
        when(historicalStatisticsService.getPredictedCycleLength()).thenReturn(28);
        when(energyLogService.getAllRatings()).thenReturn(history.stream()
                .flatMap(cycle -> List.of(
                        new EnergyLogResponse(cycle.getActualStartDate(), cycle.getCycleNumber() % 5 + 1),
                        new EnergyLogResponse(cycle.getActualStartDate().plusDays(19), 3)).stream())
                .toList());
        when(symptomLogService.getAllSymptoms()).thenReturn(List.of());

        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC);

        return new PatternService(cycleHistoryService, historicalStatisticsService,
                energyLogService, symptomLogService, new VisitorClock(clock)).findPatterns();
    }

    @Test
    void usesTheSixMostRecentCompletedCyclesWithoutAnomalies() {

        for (int i = 8; i >= 1; i--) {
            addCycle(TODAY.minusDays(i * 28L), CycleStatus.COMPLETED);
        }
        history.get(7).setAnomaly(true);

        CyclePatterns patterns = findPatterns();

        // Cycles 2 to 7: not the oldest, and not the anomalous eighth
        assertEquals(6, patterns.completedCycles());
        assertEquals(12, patterns.energyEntries().size());
        assertEquals(List.of(3, 4, 5, 1, 2, 3), patterns.energyEntries().stream()
                .filter(entry -> entry.cycleDay() == 1)
                .map(CyclePatterns.EnergyEntry::rating)
                .toList());
    }

    @Test
    void usesAnActiveCycleThatIsNotLate() {

        // The expected period date itself is not late yet
        addCycle(TODAY.minusDays(28), CycleStatus.ACTIVE);

        CyclePatterns patterns = findPatterns();

        assertEquals(0, patterns.completedCycles());
        assertEquals(2, patterns.energyEntries().size());
    }

    @Test
    void usesOnlyTheDaysUpToOvulationOfALateCycle() {

        addCycle(TODAY.minusDays(29), CycleStatus.ACTIVE);

        assertEquals(List.of(1), findPatterns().energyEntries().stream()
                .map(CyclePatterns.EnergyEntry::cycleDay)
                .toList());
    }
}
