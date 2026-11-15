package backend.service;

import backend.exception.InvalidRequestException;
import backend.exception.NotFoundException;
import backend.model.CalendarEvent;
import backend.repository.CalendarEventRepository;
import org.springframework.stereotype.Service;

import java.util.List;

// Service layer responsible for calendar event operations
@Service
public class CalendarEventService {

    // Matches the length of the event_text database column
    private static final int MAX_EVENT_TEXT_LENGTH = 255;

    // Repository used to access CalendarEvent records in the database
    private final CalendarEventRepository calendarEventRepository;

    // Constructor injection gives the service the repository it depends on
    public CalendarEventService(CalendarEventRepository calendarEventRepository) {
        this.calendarEventRepository = calendarEventRepository;
    }

    // Retrieves all calendar events from the database
    public List<CalendarEvent> getAllEvents() {
        return calendarEventRepository.findAll();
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
    public CalendarEvent addEvent(CalendarEvent calendarEvent) {

        if (calendarEvent.getEventDate() == null) {
            throw new InvalidRequestException("eventDate is required.");
        }

        validateEventText(calendarEvent.getEventText());

        return calendarEventRepository.save(calendarEvent);
    }

    // Updates an existing calendar event
    // Throws NotFoundException if no event has this ID
    public CalendarEvent updateEvent(Long id, CalendarEvent updatedEvent) {

        // Find the existing event or fail if no event exists with this ID
        CalendarEvent existingEvent = calendarEventRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Calendar event " + id + " was not found."));

        validateEventText(updatedEvent.getEventText());

        // Update only the fields that are allowed to change
        existingEvent.setEventText(updatedEvent.getEventText());

        // Save the modified entity back to the database
        return calendarEventRepository.save(existingEvent);
    }

    // Deletes the calendar event with the specified ID
    // Throws NotFoundException if no event has this ID
    public void deleteEvent(Long id) {

        if (!calendarEventRepository.existsById(id)) {
            throw new NotFoundException("Calendar event " + id + " was not found.");
        }

        calendarEventRepository.deleteById(id);
    }

}
