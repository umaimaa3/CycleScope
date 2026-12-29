package backend.dto;

import java.time.LocalDate;

// Has no id, so creating an event cannot overwrite an existing record
public record CalendarEventRequest(
        LocalDate eventDate,
        String eventText
) {
}
