package backend.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated; 

@Entity 
public class CycleHistory {

    // Primary key used to uniquely identify each historical cycle record
    // The database automatically generates the ID when a record is created
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Workspace that owns this record. Set once and never sent to the browser
    @JsonIgnore
    @Column(nullable = false, updatable = false)
    private Long workspaceId;

    // Represents if this cycle is currently ACTIVE or COMPLETED
    //
    // EnumType.STRING stores the enum name (eg. "ACTIVE") in the database
    // rather than its numeric position, making the stored value more readable
    // and safer if the enum order changes
    @Enumerated(EnumType.STRING)
    private CycleStatus status;

    // Identifies the cycle's position in the user's historical sequence
    private int cycleNumber;

    // The dates that a user logs as the start or end of their period
    private LocalDate actualStartDate;
    private LocalDate actualEndDate;

    // Actual cycle and period lengths once enough user-confirmed information exists
    private Integer actualCycleLength;
    private Integer actualPeriodLength;

    // Indicates whether this cycle should be excluded from historical 
    // prediction statistics because it entered Ghost mode 
    private boolean anomaly;

    // Date the visitor answered "still late" to the Ghost prompt for this cycle;
    // null when there is no answer
    private LocalDate lateConfirmedOn;

    // True when the visitor was not sure about this cycle's start date.
    // Measurements that depend on it get half weight in historical statistics
    private boolean startDateUncertain;

    // Stores the difference between a prediction and the actual cycle timing,
    // if prediction evaluation is used
    private Integer predictionErrorDays;

    // Stores prediction confidence if prediction evaluation uses this field
    private Integer confidence;
    
    // Timestamps used to track when the historical record was created and last updated
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public CycleHistory() {
    }

    // Creates a new historical record when a user confirms a period start
    // The cycle begins as ACTIVE and actual values are filled in as they become known
    public CycleHistory(int cycleNumber, LocalDate actualStartDate) {

        this.cycleNumber = cycleNumber;
        this.actualStartDate = actualStartDate;
        this.status = CycleStatus.ACTIVE;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(Long workspaceId) {
        this.workspaceId = workspaceId;
    }

    public int getCycleNumber() {
        return cycleNumber;
    }

    public void setCycleNumber(int cycleNumber) {
        this.cycleNumber = cycleNumber;
    }

    public LocalDate getActualStartDate() {
        return actualStartDate;
    }

    public void setActualStartDate(LocalDate actualStartDate) {
        this.actualStartDate = actualStartDate;
    }

    public LocalDate getActualEndDate() {
        return actualEndDate;
    }

    public void setActualEndDate(LocalDate actualEndDate) {
        this.actualEndDate = actualEndDate;
    }

    public Integer getActualCycleLength() {
        return actualCycleLength;
    }

    public void setActualCycleLength(Integer actualCycleLength) {
        this.actualCycleLength = actualCycleLength;
    }

    public Integer getActualPeriodLength() {
        return actualPeriodLength;
    }

    public void setActualPeriodLength(Integer actualPeriodLength) {
        this.actualPeriodLength = actualPeriodLength;
    }

    public boolean isAnomaly() { 
        return anomaly; 
    } 
    
    public void setAnomaly(boolean anomaly) {
        this.anomaly = anomaly;
    }

    public LocalDate getLateConfirmedOn() {
        return lateConfirmedOn;
    }

    public void setLateConfirmedOn(LocalDate lateConfirmedOn) {
        this.lateConfirmedOn = lateConfirmedOn;
    }

    public boolean isStartDateUncertain() {
        return startDateUncertain;
    }

    public void setStartDateUncertain(boolean startDateUncertain) {
        this.startDateUncertain = startDateUncertain;
    }

    public Integer getPredictionErrorDays() {
        return predictionErrorDays;
    }

    public void setPredictionErrorDays(Integer predictionErrorDays) {
        this.predictionErrorDays = predictionErrorDays;
    }

    public Integer getConfidence() {
        return confidence;
    }

    public void setConfidence(Integer confidence) {
        this.confidence = confidence;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public CycleStatus getStatus() {
        return status;
    }

    public void setStatus(CycleStatus status){
        this.status = status;
    }

}
