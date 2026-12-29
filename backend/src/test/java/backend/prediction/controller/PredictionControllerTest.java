package backend.prediction.controller;

import backend.config.WorkspaceConfig;
import backend.prediction.dto.CyclePredictionDTO;
import backend.prediction.dto.ProjectedCycleDTO;
import backend.prediction.engine.PredictionState;
import backend.prediction.service.PredictionService;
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

// Tests the JSON shape of the prediction endpoint, using a mocked service
// so no database is required
@WebMvcTest(
        value = PredictionController.class,
        // The session requirement is covered by WorkspaceIsolationIntegrationTest
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE, classes = WorkspaceConfig.class))
class PredictionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PredictionService predictionService;

    @Test
    void ghostPredictionIsReturnedWithStateAndProjections() throws Exception {

        CyclePredictionDTO ghostPrediction = new CyclePredictionDTO(
                43, 44, "Luteal", 28, 5,
                LocalDate.of(2026, 1, 29), LocalDate.of(2026, 2, 2),
                PredictionState.GHOST,
                LocalDate.of(2026, 1, 29), LocalDate.of(2026, 2, 13),
                16, "Luteal",
                List.of(new ProjectedCycleDTO(LocalDate.of(2026, 1, 29), LocalDate.of(2026, 2, 2)),
                        new ProjectedCycleDTO(LocalDate.of(2026, 2, 26), LocalDate.of(2026, 3, 2))),
                LocalDate.of(2026, 1, 1), 15, 15, true, false, 5,
                LocalDate.of(2026, 1, 16));

        when(predictionService.generateNextPrediction()).thenReturn(ghostPrediction);

        mockMvc.perform(get("/api/prediction"))
                .andExpect(status().isOk())
                // Existing fields are unchanged
                .andExpect(jsonPath("$.cycleDay").value(44))
                .andExpect(jsonPath("$.phase").value("Luteal"))
                .andExpect(jsonPath("$.predictedStartDate").value("2026-01-29"))
                // New fields
                .andExpect(jsonPath("$.predictionState").value("GHOST"))
                .andExpect(jsonPath("$.expectedStartDate").value("2026-01-29"))
                .andExpect(jsonPath("$.ghostThresholdDate").value("2026-02-13"))
                .andExpect(jsonPath("$.projectedCycleDay").value(16))
                .andExpect(jsonPath("$.projectedPhase").value("Luteal"))
                .andExpect(jsonPath("$.projections.length()").value(2))
                .andExpect(jsonPath("$.projections[1].startDate").value("2026-02-26"))
                .andExpect(jsonPath("$.projections[1].periodEndDate").value("2026-03-02"))
                .andExpect(jsonPath("$.cycleStartDate").value("2026-01-01"))
                .andExpect(jsonPath("$.daysLate").value(15))
                .andExpect(jsonPath("$.ovulationDay").value(15))
                .andExpect(jsonPath("$.ghostPromptDue").value(true))
                .andExpect(jsonPath("$.projectionsHidden").value(false))
                .andExpect(jsonPath("$.phasePeriodLength").value(5))
                .andExpect(jsonPath("$.earliestNextStartDate").value("2026-01-16"));
    }
}
