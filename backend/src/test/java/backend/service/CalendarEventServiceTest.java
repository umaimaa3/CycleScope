package backend.service;

import backend.exception.InvalidRequestException;
import backend.exception.NotFoundException;
import backend.model.CalendarEvent;
import backend.repository.CalendarEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Unit tests for calendar event validation, using a mocked repository
// so no Spring context or database is required
@ExtendWith(MockitoExtension.class)
class CalendarEventServiceTest {

    private static final LocalDate EVENT_DATE = LocalDate.of(2026, 10, 20);

    @Mock
    private CalendarEventRepository calendarEventRepository;

    @InjectMocks
    private CalendarEventService calendarEventService;

    private void assertRejected(CalendarEvent calendarEvent) {

        assertThrows(InvalidRequestException.class,
                () -> calendarEventService.addEvent(calendarEvent));

        verify(calendarEventRepository, never()).save(any());
    }

    @Test
    void validEventIsSaved() {

        CalendarEvent event = new CalendarEvent(EVENT_DATE, "Dentist appointment");

        calendarEventService.addEvent(event);

        verify(calendarEventRepository).save(event);
    }

    @Test
    void futureEventIsAllowed() {

        CalendarEvent event = new CalendarEvent(EVENT_DATE.plusYears(1), "Conference");

        calendarEventService.addEvent(event);

        verify(calendarEventRepository).save(event);
    }

    @Test
    void missingDateIsRejected() {
        assertRejected(new CalendarEvent(null, "Dentist appointment"));
    }

    @Test
    void blankTextIsRejected() {
        assertRejected(new CalendarEvent(EVENT_DATE, " "));
    }

    @Test
    void overlyLongTextIsRejected() {
        assertRejected(new CalendarEvent(EVENT_DATE, "x".repeat(256)));
    }

    @Test
    void updatingMissingEventIsNotFound() {

        when(calendarEventRepository.findById(7L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> calendarEventService
                .updateEvent(7L, new CalendarEvent(null, "New text")));

        verify(calendarEventRepository, never()).save(any());
    }

    @Test
    void updatingWithBlankTextIsRejected() {

        CalendarEvent existing = new CalendarEvent(EVENT_DATE, "Old text");

        when(calendarEventRepository.findById(7L)).thenReturn(Optional.of(existing));

        assertThrows(InvalidRequestException.class, () -> calendarEventService
                .updateEvent(7L, new CalendarEvent(null, "")));

        assertEquals("Old text", existing.getEventText());
        verify(calendarEventRepository, never()).save(any());
    }

    @Test
    void updatingChangesOnlyTheText() {

        CalendarEvent existing = new CalendarEvent(EVENT_DATE, "Old text");

        when(calendarEventRepository.findById(7L)).thenReturn(Optional.of(existing));

        calendarEventService.updateEvent(7L, new CalendarEvent(EVENT_DATE.plusDays(5), "New text"));

        assertEquals("New text", existing.getEventText());
        assertEquals(EVENT_DATE, existing.getEventDate());
        verify(calendarEventRepository).save(existing);
    }

    @Test
    void deletingMissingEventIsNotFound() {

        when(calendarEventRepository.existsById(7L)).thenReturn(false);

        assertThrows(NotFoundException.class, () -> calendarEventService.deleteEvent(7L));

        verify(calendarEventRepository, never()).deleteById(anyLong());
    }
}
