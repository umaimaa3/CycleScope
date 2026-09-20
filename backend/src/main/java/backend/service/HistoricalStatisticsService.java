package backend.service;

import backend.model.CycleData;
import backend.model.CycleHistory;
import backend.model.CycleStatus;
import backend.repository.CycleHistoryRepository;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

@Service
public class HistoricalStatisticsService {

    private static final int MIN_CYCLES_REQUIRED = 3;
    private static final int MAX_CYCLES_USED = 5;

    private final CycleHistoryRepository cycleHistoryRepository;
    private final CycleService cycleService;

    public HistoricalStatisticsService(
            CycleHistoryRepository cycleHistoryRepository,
            CycleService cycleService) {

        this.cycleHistoryRepository = cycleHistoryRepository;
        this.cycleService = cycleService;
    }

    // Returns the predicted cycle length using historical data when enough
    // eligible cycles exist, otherwise falls back to the user's configured value
    public int getPredictedCycleLength() {

        List<CycleHistory> eligibleCycles = getEligibleCycles(true);

        if (eligibleCycles.size() < MIN_CYCLES_REQUIRED) {
            CycleData cycleData = cycleService.getCycleData();
            return cycleData.getCycleLength();
        }

        return calculateWeightedAverage(eligibleCycles, true);
    }

    // Returns the predicted period length using historical data when enough
    // eligible cycles exist, otherwise falls back to the user's configured value
    public int getPredictedPeriodLength() {

        List<CycleHistory> eligibleCycles = getEligibleCycles(false);

        if (eligibleCycles.size() < MIN_CYCLES_REQUIRED) {
            CycleData cycleData = cycleService.getCycleData();
            return cycleData.getPeriodLength();
        }

        return calculateWeightedAverage(eligibleCycles, false);
    }

    // Gets completed cycles, excludes anomalies, removes cycles without the
    // requested measurement, and keeps the five most recent eligible cycles
    private List<CycleHistory> getEligibleCycles(boolean useCycleLength) {

        List<CycleHistory> completedCycles =
                cycleHistoryRepository.findAllByStatus(CycleStatus.COMPLETED);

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
    private int calculateWeightedAverage(
            List<CycleHistory> cycles,
            boolean useCycleLength) {

        double weightedSum = 0;
        int totalWeight = 0;

        for (int i = 0; i < cycles.size(); i++) {

            CycleHistory cycle = cycles.get(i);

            Integer value = useCycleLength
                    ? cycle.getActualCycleLength()
                    : cycle.getActualPeriodLength();

            int weight = i + 1;

            weightedSum += value * weight;
            totalWeight += weight;
        }

        return (int) Math.round(weightedSum / totalWeight);
    }
}

