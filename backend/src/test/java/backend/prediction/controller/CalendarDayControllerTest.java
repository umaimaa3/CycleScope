package backend.prediction.controller;

import backend.config.WorkspaceConfig;
import backend.exception.InvalidRequestException;
import backend.prediction.dto.CalendarDayDTO;
import backend.prediction.service.CalendarDayService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Tests the JSON shape and error responses of the calendar-days endpoint,
// using a mocked service so no database is required
@WebMvcTest(
        value = CalendarDayController.class,
        // The session requirement is covered by WorkspaceIsolationIntegrationTest
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE, classes = WorkspaceConfig.class))
class CalendarDayControllerTest {

    private static final LocalDate FROM = LocalDate.of(2026, 3, 1);
    private static final LocalDate TO = LocalDate.of(2026, 3, 2);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CalendarDayService calendarDayService;

    @Test
    void returnsOneEntryPerDate() throws Exception {

        when(calendarDayService.getCalendarDays(FROM, TO)).thenReturn(List.of(
                new CalendarDayDTO(FROM, "Menstrual", false, true, true, false),
                CalendarDayDTO.empty(TO)));

        mockMvc.perform(get("/api/calendar-days")
                        .param("from", "2026-03-01")
                        .param("to", "2026-03-02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].date").value("2026-03-01"))
                .andExpect(jsonPath("$[0].phase").value("Menstrual"))
                .andExpect(jsonPath("$[0].phaseProjected").value(false))
                .andExpect(jsonPath("$[0].periodDay").value(true))
                .andExpect(jsonPath("$[0].periodProjected").value(true))
                .andExpect(jsonPath("$[0].lateDay").value(false))
                .andExpect(jsonPath("$[1].phase").isEmpty());
    }

    @Test
    void missingDateReturnsBadRequest() throws Exception {

        mockMvc.perform(get("/api/calendar-days").param("from", "2026-03-01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unparseableDateReturnsBadRequest() throws Exception {

        mockMvc.perform(get("/api/calendar-days")
                        .param("from", "March 1")
                        .param("to", "2026-03-02"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rangeTooLongReturnsBadRequestWithMessage() throws Exception {

        when(calendarDayService.getCalendarDays(FROM, FROM.plusDays(42)))
                .thenThrow(new InvalidRequestException("A request can cover at most 42 days."));

        mockMvc.perform(get("/api/calendar-days")
                        .param("from", "2026-03-01")
                        .param("to", "2026-04-12"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("A request can cover at most 42 days."));
    }
}
