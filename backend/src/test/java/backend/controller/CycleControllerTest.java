package backend.controller;

import backend.config.WorkspaceConfig;
import backend.exception.InvalidRequestException;
import backend.model.CycleData;
import backend.service.CycleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Tests the HTTP responses of the cycle configuration endpoint, using a
// mocked service so no database is required
@WebMvcTest(
        value = CycleController.class,
        // The session requirement is covered by WorkspaceIsolationIntegrationTest
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE, classes = WorkspaceConfig.class))
class CycleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CycleService cycleService;

    @Test
    void numbersSentAsTextBySetupFormAreAccepted() throws Exception {

        // The setup page's number inputs send their values as strings
        when(cycleService.saveCycleData(argThat(data ->
                data.getCycleLength() == 28
                        && data.getPeriodLength() == 5
                        && LocalDate.of(2026, 10, 1).equals(data.getLastPeriod()))))
                .thenReturn(new CycleData(28, 5, LocalDate.of(2026, 10, 1)));

        mockMvc.perform(post("/api/cycle")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cycleLength\": \"28\", \"periodLength\": \"5\", "
                                + "\"lastPeriod\": \"2026-10-01\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cycleLength").value(28))
                .andExpect(jsonPath("$.lastPeriod").value("2026-10-01"));
    }

    @Test
    void invalidConfigurationReturnsBadRequestWithMessage() throws Exception {

        when(cycleService.saveCycleData(any()))
                .thenThrow(new InvalidRequestException("cycleLength must be between 15 and 60 days."));

        mockMvc.perform(post("/api/cycle")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cycleLength\": 70, \"periodLength\": 5, "
                                + "\"lastPeriod\": \"2026-10-01\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("cycleLength must be between 15 and 60 days."));
    }
}
