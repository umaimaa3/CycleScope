package backend.prediction.engine;

// Derived status of the active cycle relative to its expected period date.
// Calculated on every request and never stored; separate from CycleStatus.
public enum PredictionState {

    // Up to and including the expected period date
    NORMAL,

    // From the day after the expected period date until the Ghost threshold
    EXTENDED,

    // From the Ghost threshold onwards
    GHOST
}
