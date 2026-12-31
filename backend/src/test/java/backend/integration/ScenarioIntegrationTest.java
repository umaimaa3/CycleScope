package backend.integration;

import backend.model.SymptomOption;
import backend.scenario.Scenario;
import backend.service.DemoSessionService;
import backend.workspace.TimeZoneInterceptor;
import backend.workspace.WorkspaceInterceptor;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Checks the fictional starting data and reset through the real endpoints and
// the cyclescope_test database, with a fixed "today"
// Each test runs in a transaction that is rolled back afterwards
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ScenarioIntegrationTest {

    // Already 1 July in Tokyo, still 30 June in UTC
    private static final LocalDate TODAY = LocalDate.of(2026, 6, 30);

    @TestBean
    private Clock clock;

    static Clock clock() {
        return Clock.fixed(Instant.parse("2026-06-30T15:30:00Z"), ZoneOffset.UTC);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DemoSessionService demoSessionService;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private EntityManager entityManager;

    private String createSession(String timeZone) throws Exception {
        return JsonPath.read(mockMvc.perform(post("/api/demo-sessions")
                        .header(TimeZoneInterceptor.TIME_ZONE_HEADER, timeZone))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.token");
    }

    private ResultActions send(String token, HttpMethod method, String path, String body)
            throws Exception {

        MockHttpServletRequestBuilder builder = request(method, path)
                .header(WorkspaceInterceptor.SESSION_HEADER, token);

        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }

        ResultActions result = mockMvc.perform(builder);
        entityManager.flush();
        entityManager.clear();

        return result;
    }

    private ResultActions get(String token, String path) throws Exception {
        return send(token, HttpMethod.GET, path, null);
    }

    private String body(String token, String path) throws Exception {
        return get(token, path).andReturn().getResponse().getContentAsString();
    }

    // Everything the visitor can see, without record IDs and timestamps,
    // which differ between copies
    private String visibleData(String token) throws Exception {
        StringBuilder data = new StringBuilder();
        for (String path : List.of("/api/cycle", "/api/cycle-history", "/api/prediction",
                "/api/symptoms", "/api/energy-logs", "/api/calendar-events")) {
            data.append(body(token, path)
                    .replaceAll("\"id\":\\d+", "")
                    .replaceAll("\"(created|updated)At\":\"[^\"]*\"", ""));
        }
        return data.toString();
    }

    private String templates() {
        StringBuilder rows = new StringBuilder();
        for (String table : List.of("scenario", "scenario_cycle",
                "scenario_symptom", "scenario_energy", "scenario_calendar_event")) {
            rows.append(jdbcClient.sql("SELECT * FROM " + table + " ORDER BY 1, 2")
                    .query().listOfRows());
        }
        return rows.toString();
    }

    @Test
    void newSessionStartsMidCycleWithHistory() throws Exception {

        String token = createSession("UTC");

        get(token, "/api/prediction")
                .andExpect(jsonPath("$.cycleDay").value(12))
                .andExpect(jsonPath("$.predictionState").value("NORMAL"))
                .andExpect(jsonPath("$.cycleLength").value(29))
                .andExpect(jsonPath("$.periodLength").value(5))
                .andExpect(jsonPath("$.cycleStartDate").value(TODAY.minusDays(11).toString()))
                .andExpect(jsonPath("$.expectedStartDate").value(TODAY.plusDays(18).toString()));

        String history = body(token, "/api/cycle-history");
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7), JsonPath.read(history, "$[*].cycleNumber"));
        assertEquals(List.of(28, 29, 27, 30, 28, 29),
                JsonPath.read(history, "$[?(@.status == 'COMPLETED')].actualCycleLength"));
        assertEquals(List.of(5, 5, 4, 5, 6, 5, 5),
                JsonPath.read(history, "$[*].actualPeriodLength"));
        assertEquals(List.of(7), JsonPath.read(history, "$[?(@.status == 'ACTIVE')].cycleNumber"));
        assertEquals(List.of(TODAY.minusDays(7).toString()),
                JsonPath.read(history, "$[?(@.status == 'ACTIVE')].actualEndDate"));

        get(token, "/api/symptoms")
                .andExpect(jsonPath("$[?(@.logDate == '" + TODAY + "')].symptom").value("Headache"));
        get(token, "/api/calendar-events")
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[?(@.eventDate == '" + TODAY.plusDays(3) + "')].eventText")
                        .value("Dentist appointment"));
    }

    @Test
    void scenarioSymptomsAreListedOptions() throws Exception {

        String token = createSession("UTC");
        List<String> logged = JsonPath.read(body(token, "/api/symptoms"), "$[*].symptom");
        List<String> options = JsonPath.read(body(token, "/api/symptoms/options"), "$[*].label");

        assertEquals(SymptomOption.values().length, options.size());
        assertTrue(options.containsAll(logged));
    }

    @Test
    void startingDatesFollowTheVisitorsTimeZone() throws Exception {

        String token = createSession("Asia/Tokyo");

        get(token, "/api/cycle-history/current")
                .andExpect(jsonPath("$.actualStartDate").value("2026-06-20"));
        get(token, "/api/cycle").andExpect(jsonPath("$.lastPeriod").value("2026-06-20"));
    }

    @ParameterizedTest
    @CsvSource({
            "REGULAR, 12, NORMAL, 0, false",
            "EXTENDED, 36, EXTENDED, 6, false",
            "GHOST, 51, GHOST, 21, true"
    })
    void scenarioProducesItsPredictionState(
            Scenario scenario, int cycleDay, String state, int daysLate, boolean ghostPromptDue)
            throws Exception {

        String token = demoSessionService.createSession(scenario).getToken().toString();

        // GHOST also returns the projected cycle that contains today
        get(token, "/api/prediction")
                .andExpect(jsonPath("$.cycleDay").value(cycleDay))
                .andExpect(jsonPath("$.predictionState").value(state))
                .andExpect(jsonPath("$.daysLate").value(daysLate))
                .andExpect(jsonPath("$.cycleLength").value(29))
                .andExpect(jsonPath("$.ghostPromptDue").value(ghostPromptDue))
                .andExpect(jsonPath("$.projections.length()").value(ghostPromptDue ? 4 : 3));
    }

    @Test
    void resetRestoresTheStartingDataOfOneSessionOnly() throws Exception {

        String visitor = createSession("UTC");
        String other = createSession("UTC");
        String startingData = visibleData(visitor);
        String templatesBefore = templates();

        for (String token : List.of(visitor, other)) {
            changeEverything(token);
        }
        String otherData = visibleData(other);
        assertNotEquals(startingData, visibleData(visitor));

        send(visitor, HttpMethod.POST, "/api/demo-sessions/reset", null)
                .andExpect(status().isNoContent());

        assertEquals(startingData, visibleData(visitor));
        assertEquals(otherData, visibleData(other));
        assertEquals(templatesBefore, templates());
    }

    @Test
    void newSessionHasEnergyHistoryButNoneForToday() throws Exception {

        String energy = body(createSession("UTC"), "/api/energy-logs");
        List<String> dates = JsonPath.read(energy, "$[*].logDate");

        assertEquals(TODAY.minusDays(182).toString(), dates.get(0));
        assertEquals(TODAY.minusDays(1).toString(), dates.get(dates.size() - 1));

        // Some days are missing on purpose
        assertEquals(159, dates.size());
    }

    // The patterns the fictional data was written to show
    @Test
    void newSessionShowsItsEnergyAndSymptomPatterns() throws Exception {

        String patterns = body(createSession("UTC"), "/api/patterns");

        assertEquals("PATTERN", JsonPath.read(patterns, "$.energyStatus"));
        assertEquals(6, JsonPath.<Integer>read(patterns, "$.completedCycles"));
        assertEquals(29, JsonPath.<Integer>read(patterns, "$.energyDays.length()"));
        assertEquals(
                List.of("LOW 1-3", "HIGH 9-17", "LOW 25-29"),
                describe(patterns, "$.energyStretches[*]", "level"));
        assertEquals(
                List.of("Cramps 1-3", "Fatigue 1-4", "Focused 9-10", "Motivated 10-11",
                        "Sociable 14-15", "Cravings 27-28", "Bloating 28-29"),
                describe(patterns, "$.symptomPatterns[*]", "symptom"));
    }

    private static List<String> describe(String json, String path, String name) {
        List<Map<String, Object>> found = JsonPath.read(json, path);
        return found.stream()
                .map(item -> item.get(name) + " " + item.get("fromDay") + "-" + item.get("toDay"))
                .toList();
    }

    private void changeEverything(String token) throws Exception {

        send(token, HttpMethod.PUT, "/api/energy-logs/" + TODAY, "{\"rating\": 5}")
                .andExpect(status().isOk());

        int symptomId = JsonPath.read(body(token, "/api/symptoms"), "$[0].id");

        send(token, HttpMethod.POST, "/api/cycle",
                "{\"cycleLength\": 40, \"periodLength\": 7, \"lastPeriod\": \"2026-06-01\"}")
                .andExpect(status().isOk());
        send(token, HttpMethod.DELETE, "/api/symptoms/" + symptomId, null)
                .andExpect(status().isOk());
        send(token, HttpMethod.POST, "/api/calendar-events",
                "{\"eventDate\": \"2026-07-04\", \"eventText\": \"Picnic\"}")
                .andExpect(status().isOk());

        int cycleId = JsonPath.read(body(token, "/api/cycle-history/current"), "$.id");
        send(token, HttpMethod.DELETE, "/api/cycle-history/" + cycleId, null)
                .andExpect(status().isOk());
    }
}
