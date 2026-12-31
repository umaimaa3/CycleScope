package backend.model;

import java.util.Arrays;

// The symptoms a visitor can log. Only these are accepted, so visitors cannot
// enter personal details as free text. The label is stored in symptom_log
public enum SymptomOption {

    CRAMPS("Cramps", false),
    HEADACHE("Headache", false),
    FATIGUE("Fatigue", false),
    BLOATING("Bloating", false),
    MOOD_CHANGES("Mood changes", false),
    BACK_PAIN("Back pain", false),
    ACNE("Acne", false),
    CRAVINGS("Cravings", false),
    NAUSEA("Nausea", false),

    FOCUSED("Focused", true),
    MOTIVATED("Motivated", true),
    GOOD_MOOD("Good mood", true),
    CALM("Calm", true),
    SOCIABLE("Sociable", true);

    private final String label;
    private final boolean positive;

    SymptomOption(String label, boolean positive) {
        this.label = label;
        this.positive = positive;
    }

    public String getLabel() {
        return label;
    }

    public boolean isPositive() {
        return positive;
    }

    public static boolean isKnown(String label) {
        return Arrays.stream(values()).anyMatch(option -> option.label.equals(label));
    }
}
