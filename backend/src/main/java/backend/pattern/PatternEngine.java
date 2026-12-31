package backend.pattern;

import backend.pattern.CyclePatterns.EnergyDay;
import backend.pattern.CyclePatterns.EnergyEntry;
import backend.pattern.CyclePatterns.EnergyLevel;
import backend.pattern.CyclePatterns.EnergyStatus;
import backend.pattern.CyclePatterns.EnergyStretch;
import backend.pattern.CyclePatterns.SymptomPattern;
import backend.prediction.engine.PredictionEngine;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;

// Finds stretches of higher or lower energy and the usual days of each
// symptom, by the rules in PROJECT_SPEC.md Section 7
// This class does not access the database or manage application state
public class PatternEngine {

    // Most recent completed cycles used, in addition to the active cycle
    public static final int MAX_COMPLETED_CYCLES = 6;

    // Cycles needed for a day's estimate, a stretch, or a symptom's usual day
    static final int MIN_CYCLES = 3;

    static final int MIN_STRETCH_DAYS = 2;

    // Weight of an entry from the day before or after the estimated day
    private static final double NEIGHBOUR_WEIGHT = 0.5;

    // Smallest difference from the person's average that counts, in rating points
    private static final double MIN_DIFFERENCE = 0.5;

    // How many standard errors a difference must reach. Without this, random
    // variation was often reported as a pattern
    private static final double MIN_STANDARD_ERRORS = 2.5;

    // Share of cycle days that need an estimate before energy is called steady
    private static final double STEADY_COVERAGE = 0.8;

    // A cycle to use. For the active cycle, length is the predicted length;
    // late means that its expected period date has passed
    public record Cycle(LocalDate startDate, int length, boolean late) {}

    public record Rating(LocalDate date, int rating) {}

    public record Symptom(LocalDate date, String symptom) {}

    // A cycle (its position in the list) and a day of the predicted cycle
    private record Position(int cycle, int day) {}

    private record PlacedRating(Position position, int rating) {}

    public static CyclePatterns findPatterns(
            int predictedCycleLength,
            List<Cycle> cycles,
            int completedCycles,
            List<Rating> ratings,
            List<Symptom> symptoms) {

        List<PlacedRating> placedRatings = new ArrayList<>();
        for (Rating rating : ratings) {
            Position position = findPosition(rating.date(), cycles, predictedCycleLength);
            if (position != null) {
                placedRatings.add(new PlacedRating(position, rating.rating()));
            }
        }

        Map<String, Set<Position>> placedSymptoms = new TreeMap<>();
        for (Symptom symptom : symptoms) {
            Position position = findPosition(symptom.date(), cycles, predictedCycleLength);
            if (position != null) {
                placedSymptoms.computeIfAbsent(symptom.symptom(), name -> new HashSet<>()).add(position);
            }
        }

        Map<Integer, Double> estimates = estimateDays(placedRatings, predictedCycleLength);
        Double average = estimates.isEmpty() ? null : average(estimates.values());
        List<EnergyStretch> stretches =
                findEnergyStretches(placedRatings, estimates, average, predictedCycleLength);

        return new CyclePatterns(
                predictedCycleLength,
                completedCycles,
                energyStatus(stretches, completedCycles, estimates.size(), predictedCycleLength),
                average,
                estimates.entrySet().stream()
                        .map(day -> new EnergyDay(day.getKey(), day.getValue()))
                        .toList(),
                placedRatings.stream()
                        .map(rating -> new EnergyEntry(rating.position().day(), rating.rating()))
                        .toList(),
                stretches,
                findSymptomPatterns(placedRatings, placedSymptoms, predictedCycleLength)
        );
    }

    // Finds the matching day of a cycle of the predicted length, or null when
    // there is none. Days up to ovulation are counted from the cycle's start,
    // and later days back from the next period, because cycles mostly differ
    // in length before ovulation
    static Integer matchingDay(int cycleDay, Cycle cycle, int predictedCycleLength) {

        int ovulationDay = ovulationDay(cycle.length());
        int predictedOvulationDay = ovulationDay(predictedCycleLength);

        if (cycleDay <= ovulationDay) {
            return cycleDay <= predictedOvulationDay ? cycleDay : null;
        }

        // While a period is late, the next period to count back from is unknown
        if (cycle.late()) {
            return null;
        }

        int day = predictedCycleLength - (cycle.length() - cycleDay);
        return day > predictedOvulationDay ? day : null;
    }

    // The 1-based ovulation day
    private static int ovulationDay(int cycleLength) {
        return PredictionEngine.calculateOvulationDayIndex(cycleLength) + 1;
    }

    private static Position findPosition(LocalDate date, List<Cycle> cycles, int predictedCycleLength) {

        for (int i = 0; i < cycles.size(); i++) {
            Cycle cycle = cycles.get(i);
            long cycleDay = ChronoUnit.DAYS.between(cycle.startDate(), date) + 1;

            if (cycleDay >= 1 && cycleDay <= cycle.length()) {
                Integer day = matchingDay((int) cycleDay, cycle, predictedCycleLength);
                return day == null ? null : new Position(i, day);
            }
        }

        return null;
    }

    private static double weight(PlacedRating rating, int day) {
        return switch (Math.abs(rating.position().day() - day)) {
            case 0 -> 1;
            case 1 -> NEIGHBOUR_WEIGHT;
            default -> 0;
        };
    }

    // The weighted average for each day that has entries from enough cycles
    private static Map<Integer, Double> estimateDays(List<PlacedRating> ratings, int cycleLength) {

        Map<Integer, Double> estimates = new TreeMap<>();

        for (int day = 1; day <= cycleLength; day++) {
            double weightedSum = 0;
            double totalWeight = 0;
            Set<Integer> cycles = new HashSet<>();

            for (PlacedRating rating : ratings) {
                double weight = weight(rating, day);
                if (weight > 0) {
                    weightedSum += weight * rating.rating();
                    totalWeight += weight;
                    cycles.add(rating.position().cycle());
                }
            }

            if (cycles.size() >= MIN_CYCLES) {
                estimates.put(day, weightedSum / totalWeight);
            }
        }

        return estimates;
    }

    // The standard error of a day's estimate, using the spread of all ratings
    private static double standardError(List<PlacedRating> ratings, int day, double deviation) {

        double totalWeight = 0;
        double squaredWeight = 0;

        for (PlacedRating rating : ratings) {
            double weight = weight(rating, day);
            totalWeight += weight;
            squaredWeight += weight * weight;
        }

        return deviation * Math.sqrt(squaredWeight) / totalWeight;
    }

    private static List<EnergyStretch> findEnergyStretches(
            List<PlacedRating> ratings, Map<Integer, Double> estimates, Double average, int cycleLength) {

        List<EnergyStretch> stretches = new ArrayList<>();
        if (average == null) {
            return stretches;
        }

        double deviation = standardDeviation(ratings);

        for (EnergyLevel level : EnergyLevel.values()) {
            int side = level == EnergyLevel.HIGH ? 1 : -1;

            IntPredicate differs = day -> estimates.containsKey(day)
                    && side * (estimates.get(day) - average) >= MIN_DIFFERENCE;
            IntPredicate differsClearly = day -> differs.test(day)
                    && side * (estimates.get(day) - average)
                            >= MIN_STANDARD_ERRORS * standardError(ratings, day, deviation);

            List<DayRange> clearRanges = findRanges(differsClearly, cycleLength).stream()
                    .filter(range -> mostCyclesAgree(ratings, range, average, side))
                    .toList();

            // Extending a clear range over its neighbours that differ less
            // clearly gives the whole range of differing days around it
            for (DayRange range : findRanges(differs, cycleLength)) {
                if (clearRanges.stream().anyMatch(range::contains)) {
                    stretches.add(new EnergyStretch(
                            range.from(), range.to(), level, ratingsByCycle(ratings, range).size()));
                }
            }
        }

        stretches.sort(Comparator.comparingInt(EnergyStretch::fromDay));
        return stretches;
    }

    // At least two thirds of the cycles with ratings in the range must be on
    // the same side of the average, so one unusual cycle cannot cause a pattern
    private static boolean mostCyclesAgree(
            List<PlacedRating> ratings, DayRange range, double average, int side) {

        Map<Integer, Double> byCycle = ratingsByCycle(ratings, range);
        long agreeing = byCycle.values().stream()
                .filter(cycleAverage -> side * (cycleAverage - average) > 0)
                .count();

        return byCycle.size() >= MIN_CYCLES && agreeing * 3 >= byCycle.size() * 2L;
    }

    // Each cycle's average rating in the range, for cycles that have one
    private static Map<Integer, Double> ratingsByCycle(List<PlacedRating> ratings, DayRange range) {
        return ratings.stream()
                .filter(rating -> range.contains(rating.position().day()))
                .collect(Collectors.groupingBy(
                        rating -> rating.position().cycle(),
                        Collectors.averagingInt(PlacedRating::rating)));
    }

    private static EnergyStatus energyStatus(
            List<EnergyStretch> stretches, int completedCycles, int estimatedDays, int cycleLength) {

        if (!stretches.isEmpty()) {
            return EnergyStatus.PATTERN;
        }

        boolean enoughData = completedCycles >= MAX_COMPLETED_CYCLES
                && estimatedDays >= STEADY_COVERAGE * cycleLength;

        return enoughData ? EnergyStatus.STEADY : EnergyStatus.NOT_ENOUGH_DATA;
    }

    // A symptom's usual days are those on which it was logged in enough cycles,
    // and in at least half of the cycles with any entry that day. A day with
    // nothing logged is unknown, not symptom-free
    private static List<SymptomPattern> findSymptomPatterns(
            List<PlacedRating> ratings, Map<String, Set<Position>> symptoms, int cycleLength) {

        Set<Position> logged = new HashSet<>();
        ratings.forEach(rating -> logged.add(rating.position()));
        symptoms.values().forEach(logged::addAll);

        List<SymptomPattern> patterns = new ArrayList<>();

        symptoms.forEach((symptom, positions) -> {
            IntPredicate usual = day -> {
                long withSymptom = countOn(positions, day);
                return withSymptom >= MIN_CYCLES && withSymptom * 2 >= countOn(logged, day);
            };

            for (DayRange range : findRanges(usual, cycleLength)) {
                int cycles = (int) positions.stream()
                        .filter(position -> range.contains(position.day()))
                        .map(Position::cycle)
                        .distinct()
                        .count();
                patterns.add(new SymptomPattern(symptom, range.from(), range.to(), cycles));
            }
        });

        patterns.sort(Comparator.comparingInt(SymptomPattern::fromDay));
        return patterns;
    }

    private static long countOn(Set<Position> positions, int day) {
        return positions.stream().filter(position -> position.day() == day).count();
    }

    private record DayRange(int from, int to) {

        boolean contains(int day) {
            return day >= from && day <= to;
        }

        boolean contains(DayRange other) {
            return contains(other.from) && contains(other.to);
        }
    }

    // The longest runs of consecutive days that match, without runs that are too short
    private static List<DayRange> findRanges(IntPredicate matches, int cycleLength) {

        List<DayRange> ranges = new ArrayList<>();
        int from = 1;

        for (int day = 1; day <= cycleLength + 1; day++) {
            if (day > cycleLength || !matches.test(day)) {
                if (day - from >= MIN_STRETCH_DAYS) {
                    ranges.add(new DayRange(from, day - 1));
                }
                from = day + 1;
            }
        }

        return ranges;
    }

    private static double average(Iterable<Double> values) {
        double sum = 0;
        int count = 0;
        for (double value : values) {
            sum += value;
            count++;
        }
        return sum / count;
    }

    private static double standardDeviation(List<PlacedRating> ratings) {
        double mean = average(ratings.stream().map(rating -> (double) rating.rating()).toList());
        return Math.sqrt(average(ratings.stream()
                .map(rating -> Math.pow(rating.rating() - mean, 2))
                .toList()));
    }
}
