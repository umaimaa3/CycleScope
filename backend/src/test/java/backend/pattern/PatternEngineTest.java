package backend.pattern;

import backend.pattern.CyclePatterns.EnergyEntry;
import backend.pattern.CyclePatterns.EnergyLevel;
import backend.pattern.CyclePatterns.EnergyStatus;
import backend.pattern.CyclePatterns.EnergyStretch;
import backend.pattern.CyclePatterns.SymptomPattern;
import backend.pattern.PatternEngine.Cycle;
import backend.pattern.PatternEngine.Rating;
import backend.pattern.PatternEngine.Symptom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.IntUnaryOperator;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Uses made-up people whose real pattern is known
class PatternEngineTest {

    private static final int LENGTH = 28;
    private static final LocalDate FIRST_START = LocalDate.of(2026, 1, 1);

    private static List<Cycle> cycles(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> new Cycle(start(i), LENGTH, false))
                .toList();
    }

    private static LocalDate start(int cycle) {
        return FIRST_START.plusDays((long) cycle * LENGTH);
    }

    private static LocalDate date(int cycle, int day) {
        return start(cycle).plusDays(day - 1);
    }

    // Rates every day of every cycle by its cycle day
    private static List<Rating> ratings(int cycles, IntUnaryOperator ratingOnDay) {
        List<Rating> ratings = new ArrayList<>();
        for (int cycle = 0; cycle < cycles; cycle++) {
            for (int day = 1; day <= LENGTH; day++) {
                ratings.add(new Rating(date(cycle, day), ratingOnDay.applyAsInt(day)));
            }
        }
        return ratings;
    }

    private static CyclePatterns find(int cycles, List<Rating> ratings, List<Symptom> symptoms) {
        return PatternEngine.findPatterns(LENGTH, cycles(cycles), cycles, ratings, symptoms);
    }

    // The averages over neighbouring days can widen a stretch by a day
    @ParameterizedTest
    @CsvSource({"1, 2", "3, 5", "14, 17"})
    void findsLowDaysWhereverTheyAre(int from, int to) {

        CyclePatterns patterns = find(
                6, ratings(6, day -> day >= from && day <= to ? 1 : 4), List.of());

        assertEquals(EnergyStatus.PATTERN, patterns.energyStatus());
        assertEquals(1, patterns.energyStretches().size());

        EnergyStretch stretch = patterns.energyStretches().get(0);
        assertEquals(EnergyLevel.LOW, stretch.level());
        assertEquals(6, stretch.cycles());
        assertTrue(Math.abs(stretch.fromDay() - from) <= 1, stretch.toString());
        assertTrue(Math.abs(stretch.toDay() - to) <= 1, stretch.toString());
    }

    @Test
    void findsHighAndLowStretchesInOrder() {

        CyclePatterns patterns = find(
                6, ratings(6, day -> day <= 4 ? 1 : day >= 12 && day <= 15 ? 5 : 3), List.of());

        assertEquals(
                List.of(EnergyLevel.LOW, EnergyLevel.HIGH),
                patterns.energyStretches().stream().map(EnergyStretch::level).toList());
    }

    @Test
    void sameRatingEveryDayIsSteady() {

        CyclePatterns patterns = find(6, ratings(6, day -> 3), List.of());

        assertEquals(EnergyStatus.STEADY, patterns.energyStatus());
        assertEquals(3.0, patterns.averageEnergy());
        assertEquals(LENGTH, patterns.energyDays().size());
        assertTrue(patterns.energyStretches().isEmpty());
    }

    @Test
    void isNotCalledSteadyWithFewerThanSixCompletedCycles() {
        assertEquals(EnergyStatus.NOT_ENOUGH_DATA,
                find(5, ratings(5, day -> 3), List.of()).energyStatus());
    }

    @Test
    void isNotCalledSteadyWhenTooFewDaysAreLogged() {

        // Days 1 to 21 are logged, so day 22 is estimated too: 22 of 28 is 79%
        List<Rating> ratings = ratings(6, day -> 3).stream()
                .filter(rating -> (rating.date().toEpochDay() - FIRST_START.toEpochDay()) % LENGTH < 21)
                .toList();

        CyclePatterns patterns = find(6, ratings, List.of());

        assertEquals(22, patterns.energyDays().size());
        assertEquals(EnergyStatus.NOT_ENOUGH_DATA, patterns.energyStatus());
    }

    @Test
    void estimatesNothingFromTwoCycles() {

        CyclePatterns patterns = find(2, ratings(2, day -> day <= 3 ? 1 : 5), List.of());

        assertEquals(EnergyStatus.NOT_ENOUGH_DATA, patterns.energyStatus());
        assertNull(patterns.averageEnergy());
        assertTrue(patterns.energyDays().isEmpty());
        assertEquals(56, patterns.energyEntries().size());
    }

    @Test
    void worksWithNothingLogged() {

        CyclePatterns patterns =
                PatternEngine.findPatterns(LENGTH, List.of(), 0, List.of(), List.of());

        assertEquals(EnergyStatus.NOT_ENOUGH_DATA, patterns.energyStatus());
        assertTrue(patterns.symptomPatterns().isEmpty());
    }

    @Test
    void oneVeryUnusualCycleIsNotAPattern() {

        List<Rating> ratings = new ArrayList<>(ratings(6, day -> 4));
        ratings.replaceAll(rating -> rating.date().isBefore(date(0, 6))
                ? new Rating(rating.date(), 1) : rating);

        assertTrue(find(6, ratings, List.of()).energyStretches().isEmpty());
    }

    @Test
    void estimateGivesNeighbouringDaysHalfWeight() {

        CyclePatterns patterns = find(3, ratings(3, day -> day == 10 ? 5 : 1), List.of());

        // Day 10: (5 + 0.5 + 0.5) / 2; day 9: (1 + 0.5 + 2.5) / 2
        assertEquals(3.0, patterns.energyDays().get(9).estimate(), 1e-9);
        assertEquals(2.0, patterns.energyDays().get(8).estimate(), 1e-9);
        assertEquals(1.0, patterns.energyDays().get(7).estimate(), 1e-9);
    }

    // The predicted cycle has 28 days and ovulation on day 15. A 31-day cycle
    // ovulates on day 18, a 26-day one on day 13
    @ParameterizedTest
    @CsvSource(nullValues = "none", value = {
            "31, 1, 1", "31, 15, 15", "31, 16, none", "31, 18, none", "31, 19, 16", "31, 31, 28",
            "26, 13, 13", "26, 14, 16", "26, 26, 28"
    })
    void linesUpCyclesOfDifferentLengths(int cycleLength, int cycleDay, Integer expected) {
        assertEquals(expected, PatternEngine.matchingDay(
                cycleDay, new Cycle(FIRST_START, cycleLength, false), LENGTH));
    }

    @Test
    void lateCycleCountsOnlyUpToOvulation() {

        Cycle late = new Cycle(FIRST_START, LENGTH, true);

        assertEquals(15, PatternEngine.matchingDay(15, late, LENGTH));
        assertNull(PatternEngine.matchingDay(16, late, LENGTH));
    }

    @Test
    void ignoresRatingsOutsideTheCyclesUsed() {

        List<Rating> ratings = List.of(
                new Rating(FIRST_START.minusDays(1), 1),
                new Rating(FIRST_START, 4),
                new Rating(FIRST_START.plusDays(LENGTH), 1));

        assertEquals(List.of(new EnergyEntry(1, 4)),
                find(1, ratings, List.of()).energyEntries());
    }

    private static List<Symptom> cramps(int cycles, int... days) {
        List<Symptom> symptoms = new ArrayList<>();
        for (int cycle = 0; cycle < cycles; cycle++) {
            for (int day : days) {
                symptoms.add(new Symptom(date(cycle, day), "Cramps"));
            }
        }
        return symptoms;
    }

    @Test
    void findsASymptomsUsualDays() {
        assertEquals(
                List.of(new SymptomPattern("Cramps", 1, 2, 3)),
                find(6, ratings(6, day -> 3), cramps(3, 1, 2)).symptomPatterns());
    }

    @Test
    void symptomNeedsThreeCyclesHalfOfTheLoggedCyclesAndTwoDays() {

        List<Rating> everyDay = ratings(6, day -> 3);

        assertTrue(find(6, everyDay, cramps(2, 1, 2)).symptomPatterns().isEmpty());
        assertTrue(find(7, ratings(7, day -> 3), cramps(3, 1, 2)).symptomPatterns().isEmpty());
        assertTrue(find(6, everyDay, cramps(6, 1, 3)).symptomPatterns().isEmpty());
    }

    @Test
    void daysWithNothingLoggedDoNotCountAgainstASymptom() {
        // Four of the seven cycles have no entries at all
        assertEquals(1, find(7, List.of(), cramps(3, 1, 2)).symptomPatterns().size());
    }

    // Noisy ratings for 300 people with a fixed seed: 85% of days logged and
    // random variation of 0.9 points
    private static double shareWithPattern(int cycles, IntUnaryOperator tenthsOnDay, EnergyLevel level) {

        Random random = new Random(1);
        int people = 300;
        int found = 0;

        for (int person = 0; person < people; person++) {
            List<Rating> ratings = new ArrayList<>();
            for (int cycle = 0; cycle < cycles; cycle++) {
                for (int day = 1; day <= LENGTH; day++) {
                    if (random.nextDouble() < 0.85) {
                        double value = tenthsOnDay.applyAsInt(day) / 10.0 + 0.9 * random.nextGaussian();
                        ratings.add(new Rating(date(cycle, day),
                                (int) Math.clamp(Math.round(value), 1, 5)));
                    }
                }
            }
            if (find(cycles, ratings, List.of()).energyStretches().stream()
                    .anyMatch(stretch -> level == null || stretch.level() == level)) {
                found++;
            }
        }

        return (double) found / people;
    }

    @Test
    void randomVariationIsRarelyReportedAsAPattern() {
        double three = shareWithPattern(3, day -> 32, null);
        double six = shareWithPattern(6, day -> 32, null);
        assertTrue(three <= 0.08, "3 cycles: " + three);
        assertTrue(six <= 0.05, "6 cycles: " + six);
    }

    @ParameterizedTest
    @CsvSource({"1, 2", "3, 5", "14, 17"})
    void findsMostClearPatternsDespiteRandomVariation(int from, int to) {
        double found = shareWithPattern(
                6, day -> day >= from && day <= to ? 17 : 32, EnergyLevel.LOW);
        assertTrue(found >= 0.8, "found: " + found);
    }
}
