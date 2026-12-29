package backend.service;

import backend.dto.CalendarEventRequest;
import backend.exception.InvalidRequestException;
import backend.exception.NotFoundException;
import backend.model.CalendarEvent;
import backend.repository.CalendarEventRepository;
import backend.workspace.CurrentWorkspace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Unit tests for calendar event validation, using a mocked repository
// so no Spring context or database is required
@ExtendWith(MockitoExtension.class)
class CalendarEventServiceTest {

    private static final LocalDate EVENT_DATE = LocalDate.of(2026, 10, 20);
    private static final Long WORKSPACE_ID = 3L;

    @Mock
    private CalendarEventRepository calendarEventRepository;

    private CalendarEventService calendarEventService;

    @BeforeEach
    void createService() {
        calendarEventService = new CalendarEventService(calendarEventRepository, workspace());
    }

    // The workspace every query in these tests must be limited to
    private static CurrentWorkspace workspace() {
        CurrentWorkspace workspace = new CurrentWorkspace();
        workspace.setId(WORKSPACE_ID);
        return workspace;
    }

    private void assertRejected(CalendarEventRequest request) {

        assertThrows(InvalidRequestException.class,
                () -> calendarEventService.addEvent(request));

        verify(calendarEventRepository, never()).save(any());
    }

    private CalendarEvent savedEvent() {
        ArgumentCaptor<CalendarEvent> captor = ArgumentCaptor.forClass(CalendarEvent.class);
        verify(calendarEventRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void validEventIsSaved() {

        calendarEventService.addEvent(new CalendarEventRequest(EVENT_DATE, "Dentist appointment"));

        CalendarEvent saved = savedEvent();
        assertEquals(EVENT_DATE, saved.getEventDate());
        assertEquals("Dentist appointment", saved.getEventText());
        assertEquals(WORKSPACE_ID, saved.getWorkspaceId());
    }

    @Test
    void futureEventIsAllowed() {

        calendarEventService.addEvent(
                new CalendarEventRequest(EVENT_DATE.plusYears(1), "Conference"));

        assertEquals(EVENT_DATE.plusYears(1), savedEvent().getEventDate());
    }

    @Test
    void missingDateIsRejected() {
        assertRejected(new CalendarEventRequest(null, "Dentist appointment"));
    }

    @Test
    void blankTextIsRejected() {
        assertRejected(new CalendarEventRequest(EVENT_DATE, " "));
    }

    @Test
    void overlyLongTextIsRejected() {
        assertRejected(new CalendarEventRequest(EVENT_DATE, "x".repeat(256)));
    }

    @Test
    void updatingMissingEventIsNotFound() {

        when(calendarEventRepository.findByIdAndWorkspaceId(7L, WORKSPACE_ID)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> calendarEventService
                .updateEvent(7L, new CalendarEventRequest(null, "New text")));

        verify(calendarEventRepository, never()).save(any());
    }

    @Test
    void updatingWithBlankTextIsRejected() {

        CalendarEvent existing = new CalendarEvent(EVENT_DATE, "Old text");

        when(calendarEventRepository.findByIdAndWorkspaceId(7L, WORKSPACE_ID)).thenReturn(Optional.of(existing));

        assertThrows(InvalidRequestException.class, () -> calendarEventService
                .updateEvent(7L, new CalendarEventRequest(null, "")));

        assertEquals("Old text", existing.getEventText());
        verify(calendarEventRepository, never()).save(any());
    }

    @Test
    void updatingChangesOnlyTheText() {

        CalendarEvent existing = new CalendarEvent(EVENT_DATE, "Old text");

        when(calendarEventRepository.findByIdAndWorkspaceId(7L, WORKSPACE_ID)).thenReturn(Optional.of(existing));

        calendarEventService.updateEvent(7L, new CalendarEventRequest(EVENT_DATE.plusDays(5), "New text"));

        assertEquals("New text", existing.getEventText());
        assertEquals(EVENT_DATE, existing.getEventDate());
        verify(calendarEventRepository).save(existing);
    }

    @Test
    void deletingMissingEventIsNotFound() {

        when(calendarEventRepository.findByIdAndWorkspaceId(7L, WORKSPACE_ID))
                .thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> calendarEventService.deleteEvent(7L));

        verify(calendarEventRepository, never()).delete(any());
    }
}
