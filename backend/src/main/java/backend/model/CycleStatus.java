package backend.model;

/**
 * Represents the lifecycle state of a confirmed cycle.
 *
 * ACTIVE means the cycle has started and is currently ongoing.
 * COMPLETED means the cycle has ended because the next cycle has started.
*/

public enum CycleStatus {
    ACTIVE, 
    COMPLETED
}
