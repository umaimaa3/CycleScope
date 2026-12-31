package backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.time.LocalDate;

// A visitor's energy rating for one day
// Read-only here: EnergyLogRepository.saveRating writes the rows
@Entity
public class EnergyLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Workspace that owns this record
    @Column(nullable = false, updatable = false)
    private Long workspaceId;

    private LocalDate logDate;

    // From 1 (very low) to 5 (very high)
    private int rating;

    protected EnergyLog() {}

    public LocalDate getLogDate() {
        return logDate;
    }

    public int getRating() {
        return rating;
    }
}
