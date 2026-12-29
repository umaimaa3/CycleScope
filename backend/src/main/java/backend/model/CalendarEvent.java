package backend.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.time.LocalDate;

@Entity
public class CalendarEvent {

    // Primary key for uniquely identifying each calendar event in the database
    // The database automatically generates the ID when a new event is inserted
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Workspace that owns this record. Set once and never sent to the browser
    @JsonIgnore
    @Column(nullable = false, updatable = false)
    private Long workspaceId;

    // Stores the date associated with the calendar event
    private LocalDate eventDate;

    // Stores the text/content displayed for the calendar event
    private String eventText;

    // Required by JPA to create an entity when retrieving records from the database
    public CalendarEvent() {}

    // Convenience constructor for creating a new calendar event with its initial data
    public CalendarEvent(LocalDate eventDate, String eventText) {
        this.eventDate = eventDate;
        this.eventText = eventText;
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

    public LocalDate getEventDate() {
        return eventDate;
    }

    public String getEventText() {
        return eventText;
    }

    public void setEventDate(LocalDate eventDate) {
        this.eventDate = eventDate;
    }

    public void setEventText(String eventText) {
        this.eventText = eventText;
    }
    
}
