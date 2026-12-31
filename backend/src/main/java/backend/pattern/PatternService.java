package backend.pattern;

import backend.model.CycleHistory;
import backend.model.CycleStatus;
import backend.service.CycleHistoryService;
import backend.service.EnergyLogService;
import backend.service.HistoricalStatisticsService;
import backend.service.SymptomLogService;
import backend.workspace.VisitorClock;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// Loads the current workspace's history and passes it to the pattern engine
@Service
public class PatternService {

    private final CycleHistoryService cycleHistoryService;
    private final HistoricalStatisticsService historicalStatisticsService;
    private final EnergyLogService energyLogService;
    private final SymptomLogService symptomLogService;
    private final VisitorClock visitorClock;

    public PatternService(
            CycleHistoryService cycleHistoryService,
            HistoricalStatisticsService historicalStatisticsService,
            EnergyLogService energyLogService,
            SymptomLogService symptomLogService,
            VisitorClock visitorClock) {
        this.cycleHistoryService = cycleHistoryService;
        this.historicalStatisticsService = historicalStatisticsService;
        this.energyLogService = energyLogService;
        this.symptomLogService = symptomLogService;
        this.visitorClock = visitorClock;
    }

    public CyclePatterns findPatterns() {

        int predictedCycleLength = historicalStatisticsService.getPredictedCycleLength();
        List<CycleHistory> history = cycleHistoryService.getAllCycles();

        List<PatternEngine.Cycle> cycles = new ArrayList<>(history.stream()
                .filter(cycle -> cycle.getStatus() == CycleStatus.COMPLETED)
                .filter(cycle -> !cycle.isAnomaly() && cycle.getActualCycleLength() != null)
                .sorted(Comparator.comparing(CycleHistory::getCycleNumber).reversed())
                .limit(PatternEngine.MAX_COMPLETED_CYCLES)
                .map(cycle -> new PatternEngine.Cycle(
                        cycle.getActualStartDate(), cycle.getActualCycleLength(), false))
                .toList());
        int completedCycles = cycles.size();

        // The active cycle is assumed to have the predicted length
        history.stream()
                .filter(cycle -> cycle.getStatus() == CycleStatus.ACTIVE)
                .map(cycle -> new PatternEngine.Cycle(
                        cycle.getActualStartDate(),
                        predictedCycleLength,
                        visitorClock.today().isAfter(
                                cycle.getActualStartDate().plusDays(predictedCycleLength))))
                .forEach(cycles::add);

        return PatternEngine.findPatterns(
                predictedCycleLength,
                cycles,
                completedCycles,
                energyLogService.getAllRatings().stream()
                        .map(log -> new PatternEngine.Rating(log.logDate(), log.rating()))
                        .toList(),
                symptomLogService.getAllSymptoms().stream()
                        .map(log -> new PatternEngine.Symptom(log.getLogDate(), log.getSymptom()))
                        .toList()
        );
    }
}
