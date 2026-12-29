package backend.service;

import backend.dto.CalendarEventRequest;
import backend.exception.InvalidRequestException;
import backend.exception.NotFoundException;
import backend.model.CalendarEvent;
import backend.repository.CalendarEventRepository;
import backend.workspace.CurrentWorkspace;
import org.springframework.stereotype.Service;

import java.util.List;

// Service layer responsible for calendar event operations
@Service
public class CalendarEventService {

    // Matches the length of the event_text database column
    private static final int MAX_EVENT_TEXT_LENGTH = 255;

    // Repository used to access CalendarEvent records in the database
    private final CalendarEventRepository calendarEventRepository;

    // Identifies the workspace all queries are limited to
    private final CurrentWorkspace currentWorkspace;

    // Constructor injection provides the repository and workspace dependencies
    public CalendarEventService(
            CalendarEventRepository calendarEventRepository,
            CurrentWorkspace currentWorkspace) {
        this.calendarEventRepository = calendarEventRepository;
        this.currentWorkspace = currentWorkspace;
    }

    // Retrieves all calendar events in the current workspace
    public List<CalendarEvent> getAllEvents() {
        return calendarEventRepository.findAllByWorkspaceId(currentWorkspace.getId());
    }

    // Finds an event in the current workspace
    // An event in another workspace is reported as not found
    private CalendarEvent findEvent(Long id) {
        return calendarEventRepository.findByIdAndWorkspaceId(id, currentWorkspace.getId())
                .orElseThrow(() -> new NotFoundException("Calendar event " + id + " was not found."));
    }

    // Rejects event text that is missing, blank, or longer than the column allows
    private void validateEventText(String eventText) {

        if (eventText == null || eventText.isBlank()) {
            throw new InvalidRequestException("eventText is required.");
        }

        if (eventText.length() > MAX_EVENT_TEXT_LENGTH) {
            throw new InvalidRequestException(
                    "eventText must be at most " + MAX_EVENT_TEXT_LENGTH + " characters.");
        }
    }

    // Saves a new calendar event to the database
    // Events may be on any date, including the future, because they are used for planning
    // Throws InvalidRequestException without saving if any value is invalid
    public CalendarEvent addEvent(CalendarEventRequest request) {

        if (request.eventDate() == null) {
            throw new InvalidRequestException("eventDate is required.");
        }

        validateEventText(request.eventText());

        CalendarEvent calendarEvent = new CalendarEvent(request.eventDate(), request.eventText());
        calendarEvent.setWorkspaceId(currentWorkspace.getId());

        return calendarEventRepository.save(calendarEvent);
    }

    // Updates an existing calendar event
    // Throws NotFoundException if no event has this ID
    public CalendarEvent updateEvent(Long id, CalendarEventRequest request) {

        // Find the existing event or fail if no event exists with this ID
        CalendarEvent existingEvent = findEvent(id);

        validateEventText(request.eventText());

        // Update only the fields that are allowed to change
        existingEvent.setEventText(request.eventText());

        // Save the modified entity back to the database
        return calendarEventRepository.save(existingEvent);
    }

    // Deletes the calendar event with the specified ID
    // Throws NotFoundException if no event has this ID
    public void deleteEvent(Long id) {
        calendarEventRepository.delete(findEvent(id));
    }

}
