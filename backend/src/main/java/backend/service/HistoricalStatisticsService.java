package backend.service;

import backend.model.CycleData;
import backend.model.CycleHistory;
import backend.model.CycleStatus;
import backend.repository.CycleHistoryRepository;
import backend.workspace.CurrentWorkspace;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class HistoricalStatisticsService {

    private static final int MIN_CYCLES_REQUIRED = 3;
    private static final int MAX_CYCLES_USED = 5;

    // Multiplies the recency weight of a measurement that depends on an
    // uncertain start date
    private static final double UNCERTAIN_WEIGHT_FACTOR = 0.5;

    private final CycleHistoryRepository cycleHistoryRepository;
    private final CycleService cycleService;
    private final CurrentWorkspace currentWorkspace;

    public HistoricalStatisticsService(
            CycleHistoryRepository cycleHistoryRepository,
            CycleService cycleService,
            CurrentWorkspace currentWorkspace) {

        this.cycleHistoryRepository = cycleHistoryRepository;
        this.cycleService = cycleService;
        this.currentWorkspace = currentWorkspace;
    }

    // Returns the predicted cycle length using historical data when enough
    // eligible cycles exist, otherwise falls back to the user's configured value
    public int getPredictedCycleLength() {

        List<CycleHistory> eligibleCycles = getEligibleCycles(true);

        if (eligibleCycles.size() < MIN_CYCLES_REQUIRED) {
            CycleData cycleData = cycleService.getCycleData();
            return cycleData.getCycleLength();
        }

        // A cycle length also depends on the next cycle's start, which may
        // belong to a completed cycle or to the active cycle
        Set<Integer> uncertainStartCycleNumbers = findUncertainStartCycleNumbers();

        return calculateWeightedAverage(
                eligibleCycles,
                true,
                cycle -> cycle.isStartDateUncertain() ||
                        uncertainStartCycleNumbers.contains(cycle.getCycleNumber() + 1)
        );
    }

    // Returns the predicted period length using historical data when enough
    // eligible cycles exist, otherwise falls back to the user's configured value
    public int getPredictedPeriodLength() {

        List<CycleHistory> eligibleCycles = getEligibleCycles(false);

        if (eligibleCycles.size() < MIN_CYCLES_REQUIRED) {
            CycleData cycleData = cycleService.getCycleData();
            return cycleData.getPeriodLength();
        }

        // A period length depends only on the cycle's own start
        return calculateWeightedAverage(
                eligibleCycles,
                false,
                CycleHistory::isStartDateUncertain
        );
    }

    // Cycle numbers of completed and active cycles whose start date is uncertain
    private Set<Integer> findUncertainStartCycleNumbers() {

        Long workspaceId = currentWorkspace.getId();

        Stream<CycleHistory> completedAndActive = Stream.concat(
                cycleHistoryRepository.findAllByWorkspaceIdAndStatus(
                        workspaceId, CycleStatus.COMPLETED).stream(),
                cycleHistoryRepository.findByWorkspaceIdAndStatus(
                        workspaceId, CycleStatus.ACTIVE).stream()
        );

        return completedAndActive
                .filter(CycleHistory::isStartDateUncertain)
                .map(CycleHistory::getCycleNumber)
                .collect(Collectors.toSet());
    }

    // Gets completed cycles, excludes anomalies, removes cycles without the
    // requested measurement, and keeps the five most recent eligible cycles
    private List<CycleHistory> getEligibleCycles(boolean useCycleLength) {

        List<CycleHistory> completedCycles =
                cycleHistoryRepository.findAllByWorkspaceIdAndStatus(
                        currentWorkspace.getId(), CycleStatus.COMPLETED);

        return completedCycles.stream()
                .filter(cycle -> !cycle.isAnomaly())
                .filter(cycle -> useCycleLength
                        ? cycle.getActualCycleLength() != null
                        : cycle.getActualPeriodLength() != null)
                .sorted(Comparator.comparing(CycleHistory::getCycleNumber).reversed())
                .limit(MAX_CYCLES_USED)
                .sorted(Comparator.comparing(CycleHistory::getCycleNumber))
                .toList();
    }

    // Calculates a recency-weighted average.
    // Older cycles receive smaller weights and newer cycles receive larger weights.
    // Measurements that depend on an uncertain start date get half weight.
    private int calculateWeightedAverage(
            List<CycleHistory> cycles,
            boolean useCycleLength,
            Predicate<CycleHistory> dependsOnUncertainStart) {

        double weightedSum = 0;
        double totalWeight = 0;

        for (int i = 0; i < cycles.size(); i++) {

            CycleHistory cycle = cycles.get(i);

            Integer value = useCycleLength
                    ? cycle.getActualCycleLength()
                    : cycle.getActualPeriodLength();

            double weight = i + 1;

            if (dependsOnUncertainStart.test(cycle)) {
                weight *= UNCERTAIN_WEIGHT_FACTOR;
            }

            weightedSum += value * weight;
            totalWeight += weight;
        }

        return (int) Math.round(weightedSum / totalWeight);
    }
}

