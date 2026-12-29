package backend.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.time.LocalDate;

@Entity 
public class CycleData {

    // Primary key used to uniquely identify the user's cycle configuration
    // The database automatically generates the ID when a record is created
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)

    private Long id;

    // Workspace that owns this record. Set once and never sent to the browser
    @JsonIgnore
    @Column(nullable = false, updatable = false)
    private Long workspaceId;
    
    // User's configured cycle length, used for initial setup and as a
    // fallback prediction parameter when insufficient historical data exists
    private int cycleLength;

    // User's configured period length, used for initial setup and as a
    // fallback prediction parameter when insufficient historical data exists
    private int periodLength;

    // User-provided start date of their most recent period
    private LocalDate lastPeriod;

    public CycleData() {}

    // Convenience constructor for creating the initial cycle configuration
    public CycleData(int cycleLength, int periodLength, LocalDate lastPeriod) {
        this.cycleLength = cycleLength;
        this.periodLength = periodLength;
        this.lastPeriod = lastPeriod;
    }

    public Long getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(Long workspaceId) {
        this.workspaceId = workspaceId;
    }

    public int getCycleLength() {
        return cycleLength;
    }

    public int getPeriodLength() {
        return periodLength;
    }

    public LocalDate getLastPeriod() {
        return lastPeriod;
    }

    public void setCycleLength(int cycleLength) {
        this.cycleLength = cycleLength;
    }

    public void setPeriodLength(int periodLength) {
        this.periodLength = periodLength;
    }

    public void setLastPeriod(LocalDate lastPeriod) {
        this.lastPeriod = lastPeriod;
    }
}
