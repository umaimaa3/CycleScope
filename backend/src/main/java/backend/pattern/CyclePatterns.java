package backend.pattern;

import java.util.List;

// The patterns found in one person's logged history, by 1-based day of a
// cycle of the predicted length. Calculated on each request and never stored.
//
// energyDays leaves out days without enough entries. energyEntries are the
// ratings behind the estimates, placed on the same cycle days
public record CyclePatterns(
        int cycleLength,
        int completedCycles,
        EnergyStatus energyStatus,
        Double averageEnergy,
        List<EnergyDay> energyDays,
        List<EnergyEntry> energyEntries,
        List<EnergyStretch> energyStretches,
        List<SymptomPattern> symptomPatterns
) {

    public enum EnergyStatus {
        // At least one stretch of higher or lower energy was found
        PATTERN,
        // Enough was logged, and no stretch was found
        STEADY,
        // No stretch was found, but too little was logged to rule one out
        NOT_ENOUGH_DATA
    }

    public enum EnergyLevel { LOW, HIGH }

    public record EnergyDay(int cycleDay, double estimate) {}

    public record EnergyEntry(int cycleDay, int rating) {}

    // cycles is the number of cycles with a rating in the stretch
    public record EnergyStretch(int fromDay, int toDay, EnergyLevel level, int cycles) {}

    // cycles is the number of cycles in which the symptom was logged on these days
    public record SymptomPattern(String symptom, int fromDay, int toDay, int cycles) {}
}
