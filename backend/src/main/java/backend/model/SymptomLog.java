package backend.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.time.LocalDate;

@Entity
public class SymptomLog {

    // Primary key used to uniquely identify each symptom entry
    // The database automatically generates the ID when a record is created
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Workspace that owns this record. Set once and never sent to the browser
    @JsonIgnore
    @Column(nullable = false, updatable = false)
    private Long workspaceId;

    // Date on which the symptom was recorded
    private LocalDate logDate;

    // Type/name of the symptom recorded by the user
    private String symptom;

    // Optional intensity of the symptom, represented on a 1–5 scale
    private Integer intensity;

    public SymptomLog() {}

    // Convenience constructor for creating a symptom log with its initial data
    public SymptomLog(LocalDate logDate, String symptom, Integer intensity) {
        this.logDate = logDate;
        this.symptom = symptom;
        this.intensity = intensity;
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

    public LocalDate getLogDate() {
        return logDate;
    }

    public String getSymptom() {
        return symptom;
    }

    public Integer getIntensity() {
        return intensity;
    }

    public void setLogDate(LocalDate logDate) {
        this.logDate = logDate;
    }

    public void setSymptom(String symptom) {
        this.symptom = symptom;
    }

    public void setIntensity(Integer intensity) {
        this.intensity = intensity;
    }
    
}
