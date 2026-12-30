package backend.integration;

import backend.model.DemoSession;
import backend.repository.DemoSessionRepository;
import backend.workspace.TimeZoneInterceptor;
import backend.workspace.WorkspaceInterceptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Checks that "today" is the visitor's date, at a moment when it is already
// 1 July in Tokyo but still 30 June in UTC and Los Angeles
// Each test runs in a transaction that is rolled back afterwards
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class VisitorTimeZoneIntegrationTest {

    @TestBean
    private Clock clock;

    static Clock clock() {
        return Clock.fixed(Instant.parse("2026-06-30T15:30:00Z"), ZoneOffset.UTC);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DemoSessionRepository demoSessionRepository;

    private String token;

    @BeforeEach
    void createEmptySession() {
        token = demoSessionRepository.save(new DemoSession(UUID.randomUUID(), clock.instant()))
                .getToken().toString();
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String timeZone)
            throws Exception {

        request.header(WorkspaceInterceptor.SESSION_HEADER, token);

        if (timeZone != null) {
            request.header(TimeZoneInterceptor.TIME_ZONE_HEADER, timeZone);
        }

        return mockMvc.perform(request);
    }

    private ResultActions logStart(String date, String timeZone) throws Exception {
        return send(post("/api/cycle-history/start")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"actualStartDate\": \"" + date + "\"}"), timeZone);
    }

    @ParameterizedTest
    @CsvSource({
            "Asia/Tokyo, 2",
            "America/Los_Angeles, 1",
            ", 1",                // missing: UTC
            "Not/AZone, 1"        // unknown: UTC
    })
    void cycleDayFollowsTheVisitorsDate(String timeZone, int expectedCycleDay) throws Exception {

        logStart("2026-06-30", timeZone).andExpect(status().isOk());

        send(get("/api/prediction"), timeZone)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cycleDay").value(expectedCycleDay));
    }

    @Test
    void futureDatesAreJudgedByTheVisitorsDate() throws Exception {

        logStart("2026-07-01", "America/Los_Angeles").andExpect(status().isBadRequest());
        logStart("2026-07-01", "Asia/Tokyo").andExpect(status().isOk());
    }
}
