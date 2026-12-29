package backend.controller;

import backend.config.WorkspaceConfig;
import backend.exception.ConflictException;
import backend.exception.InvalidRequestException;
import backend.exception.NotFoundException;
import backend.model.CycleHistory;
import backend.service.CycleHistoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Tests the HTTP responses of the cycle-history endpoints, including how
// service exceptions are converted into error responses, using a mocked
// service so no database is required
@WebMvcTest(
        value = CycleHistoryController.class,
        // The session requirement is covered by WorkspaceIsolationIntegrationTest
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE, classes = WorkspaceConfig.class))
class CycleHistoryControllerTest {

    private static final LocalDate START = LocalDate.of(2026, 10, 1);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CycleHistoryService cycleHistoryService;

    private static String startRequest(String date) {
        return "{\"actualStartDate\": \"" + date + "\"}";
    }

    private static String endRequest(String date) {
        return "{\"actualEndDate\": \"" + date + "\"}";
    }

    @Test
    void validStartReturnsTheNewCycle() throws Exception {

        when(cycleHistoryService.recordPeriodStart(START, false))
                .thenReturn(new CycleHistory(1, START));

        mockMvc.perform(post("/api/cycle-history/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(startRequest("2026-10-01")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actualStartDate").value("2026-10-01"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void invalidStartReturnsBadRequestWithMessage() throws Exception {

        when(cycleHistoryService.recordPeriodStart(START, false))
                .thenThrow(new InvalidRequestException("actualStartDate cannot be in the future."));

        mockMvc.perform(post("/api/cycle-history/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(startRequest("2026-10-01")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("actualStartDate cannot be in the future."));
    }

    @Test
    void unparseableDateReturnsBadRequest() throws Exception {

        mockMvc.perform(post("/api/cycle-history/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(startRequest("2026-13-45")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void endForMissingCycleReturnsNotFound() throws Exception {

        when(cycleHistoryService.recordPeriodEnd(eq(99L), any()))
                .thenThrow(new NotFoundException("Cycle 99 was not found."));

        mockMvc.perform(post("/api/cycle-history/99/end")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(endRequest("2026-10-05")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Cycle 99 was not found."));
    }

    @Test
    void endForCompletedCycleReturnsConflict() throws Exception {

        when(cycleHistoryService.recordPeriodEnd(eq(1L), any()))
                .thenThrow(new ConflictException(
                        "A period end can only be recorded for the active cycle."));

        mockMvc.perform(post("/api/cycle-history/1/end")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(endRequest("2026-10-05")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void missingCurrentCycleReturnsNotFound() throws Exception {

        when(cycleHistoryService.getCurrentCycle()).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/cycle-history/current"))
                .andExpect(status().isNotFound());
    }

    @Test
    void missingCycleByIdReturnsNotFound() throws Exception {

        when(cycleHistoryService.getCycleById(42L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/cycle-history/42"))
                .andExpect(status().isNotFound());
    }

    @Test
    void stillLateReturnsTheUpdatedCycle() throws Exception {

        CycleHistory cycle = new CycleHistory(1, START);
        cycle.setLateConfirmedOn(LocalDate.of(2026, 11, 20));
        when(cycleHistoryService.recordStillLate(1L)).thenReturn(cycle);

        mockMvc.perform(post("/api/cycle-history/1/still-late"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lateConfirmedOn").value("2026-11-20"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void stillLateOutsideGhostReturnsConflict() throws Exception {

        when(cycleHistoryService.recordStillLate(1L))
                .thenThrow(new ConflictException(
                        "A still-late answer can only be recorded while the cycle is in the GHOST state."));

        mockMvc.perform(post("/api/cycle-history/1/still-late"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "A still-late answer can only be recorded while the cycle is in the GHOST state."));
    }

    @Test
    void uncertainStartIsPassedToTheService() throws Exception {

        CycleHistory cycle = new CycleHistory(1, START);
        cycle.setStartDateUncertain(true);
        when(cycleHistoryService.recordPeriodStart(START, true)).thenReturn(cycle);

        mockMvc.perform(post("/api/cycle-history/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actualStartDate\": \"2026-10-01\", \"uncertain\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startDateUncertain").value(true));
    }

    @Test
    void undoReturnsOk() throws Exception {

        mockMvc.perform(delete("/api/cycle-history/1"))
                .andExpect(status().isOk());

        verify(cycleHistoryService).undoLatestPeriodStart(1L);
    }

    @Test
    void undoForCompletedCycleReturnsConflict() throws Exception {

        doThrow(new ConflictException("Undoing a period start is only possible for the active cycle."))
                .when(cycleHistoryService).undoLatestPeriodStart(1L);

        mockMvc.perform(delete("/api/cycle-history/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Undoing a period start is only possible for the active cycle."));
    }

    @Test
    void clearEndReturnsTheUpdatedCycle() throws Exception {

        when(cycleHistoryService.clearPeriodEnd(1L)).thenReturn(new CycleHistory(1, START));

        mockMvc.perform(delete("/api/cycle-history/1/end"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actualStartDate").value("2026-10-01"))
                .andExpect(jsonPath("$.actualEndDate").doesNotExist());
    }
}
