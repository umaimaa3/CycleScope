package backend.integration;

import backend.model.DemoSession;
import backend.repository.DemoSessionRepository;
import backend.workspace.WorkspaceInterceptor;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Checks through the real HTTP endpoints and the cyclescope_test database that
// every endpoint needs a demo session, and that one session cannot read or
// change another session's records
// Each test runs in a transaction that is rolled back afterwards
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkspaceIsolationIntegrationTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 30);
    private static final String EVENT = "{\"eventDate\": \"2026-06-10\", \"eventText\": \"%s\"}";
    private static final String SYMPTOM =
            "{\"logDate\": \"2026-06-10\", \"symptom\": \"%s\", \"intensity\": 3}";

    @TestBean
    private Clock clock;

    static Clock clock() {
        return Clock.fixed(
                TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(),
                ZoneOffset.UTC);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DemoSessionRepository demoSessionRepository;

    @Autowired
    private EntityManager entityManager;

    private String owner;
    private String other;

    @BeforeEach
    void createSessions() {
        owner = createSession();
        other = createSession();
    }

    // Saved directly, so the workspaces start without scenario data
    private String createSession() {
        return demoSessionRepository.save(new DemoSession(UUID.randomUUID(), clock.instant()))
                .getToken().toString();
    }

    private static <T> T read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }

    // Writes changes and clears the persistence context after each request, so
    // the next one reads from the database, as separate requests would
    private ResultActions send(String token, HttpMethod method, String path, String body)
            throws Exception {

        MockHttpServletRequestBuilder builder = request(method, path);

        if (token != null) {
            builder.header(WorkspaceInterceptor.SESSION_HEADER, token);
        }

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

    private int create(String token, String path, String body) throws Exception {
        return read(send(token, HttpMethod.POST, path, body).andExpect(status().isOk()), "$.id");
    }

    private int logStart(String token, LocalDate date) throws Exception {
        return create(token, "/api/cycle-history/start",
                "{\"actualStartDate\": \"" + date + "\"}");
    }

    // Every endpoint that needs a session
    @ParameterizedTest
    @CsvSource({
            "GET, /api/cycle", "POST, /api/cycle",
            "GET, /api/cycle-history", "GET, /api/cycle-history/1",
            "GET, /api/cycle-history/latest", "GET, /api/cycle-history/current",
            "POST, /api/cycle-history/start", "POST, /api/cycle-history/1/end",
            "POST, /api/cycle-history/1/still-late",
            "DELETE, /api/cycle-history/1", "DELETE, /api/cycle-history/1/end",
            "GET, /api/prediction", "GET, /api/patterns",
            "GET, /api/calendar-days?from=2026-06-01&to=2026-06-02",
            "GET, /api/symptoms", "GET, /api/symptoms/options", "POST, /api/symptoms", "DELETE, /api/symptoms/1",
            "GET, /api/calendar-events", "POST, /api/calendar-events",
            "PUT, /api/calendar-events/1", "DELETE, /api/calendar-events/1",
            "GET, /api/energy-logs", "PUT, /api/energy-logs/2026-06-10",
            "DELETE, /api/energy-logs/2026-06-10",
            "POST, /api/demo-sessions/reset"
    })
    void requestsWithoutAValidSessionAreRejected(String method, String path) throws Exception {

        HttpMethod httpMethod = HttpMethod.valueOf(method);

        send(null, httpMethod, path, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("A demo session is required."));

        send("not-a-token", httpMethod, path, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The demo session identifier is not valid."));

        send(UUID.randomUUID().toString(), httpMethod, path, "{}")
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.detail").value(
                        "This demo session has expired. Please start a new one."))
                // Chrome would otherwise reuse a stored 410 for the next session
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));
    }

    @Test
    void symptomsAreIsolated() throws Exception {

        int id = create(owner, "/api/symptoms", SYMPTOM.formatted("Cramps"));

        get(other, "/api/symptoms").andExpect(jsonPath("$.length()").value(0));
        send(other, HttpMethod.DELETE, "/api/symptoms/" + id, null)
                .andExpect(status().isNotFound());

        get(owner, "/api/symptoms")
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].workspaceId").doesNotExist());

        // The owner can still delete it
        send(owner, HttpMethod.DELETE, "/api/symptoms/" + id, null).andExpect(status().isOk());
        get(owner, "/api/symptoms").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void patternsUseOnlyTheSessionsOwnLogs() throws Exception {

        logStart(owner, TODAY.minusDays(10));
        logStart(other, TODAY.minusDays(10));
        send(owner, HttpMethod.PUT, "/api/energy-logs/" + TODAY, "{\"rating\": 2}")
                .andExpect(status().isOk());

        get(owner, "/api/patterns").andExpect(jsonPath("$.energyEntries.length()").value(1));
        get(other, "/api/patterns").andExpect(jsonPath("$.energyEntries.length()").value(0));
    }

    @Test
    void energyIsIsolatedAndHasOneRatingPerDay() throws Exception {

        String path = "/api/energy-logs/2026-06-10";

        send(owner, HttpMethod.PUT, path, "{\"rating\": 2}").andExpect(status().isOk());
        get(other, "/api/energy-logs").andExpect(jsonPath("$.length()").value(0));
        send(other, HttpMethod.DELETE, path, null).andExpect(status().isNotFound());

        // The other session has its own rating for the same day
        send(other, HttpMethod.PUT, path, "{\"rating\": 5}").andExpect(status().isOk());

        // Saving again replaces the rating
        send(owner, HttpMethod.PUT, path, "{\"rating\": 3}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.logDate").value("2026-06-10"))
                .andExpect(jsonPath("$.rating").value(3));
        get(owner, "/api/energy-logs")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].rating").value(3));

        send(owner, HttpMethod.DELETE, path, null).andExpect(status().isOk());
        get(owner, "/api/energy-logs").andExpect(jsonPath("$.length()").value(0));
        get(other, "/api/energy-logs").andExpect(jsonPath("$[0].rating").value(5));
    }

    @Test
    void invalidEnergyIsRejected() throws Exception {

        String today = "/api/energy-logs/" + TODAY;

        for (String body : new String[] {"{\"rating\": 0}", "{\"rating\": 6}", "{}"}) {
            send(owner, HttpMethod.PUT, today, body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("rating must be between 1 and 5."));
        }

        send(owner, HttpMethod.PUT, "/api/energy-logs/" + TODAY.plusDays(1), "{\"rating\": 3}")
                .andExpect(status().isBadRequest());
        send(owner, HttpMethod.PUT, "/api/energy-logs/yesterday", "{\"rating\": 3}")
                .andExpect(status().isBadRequest());

        get(owner, "/api/energy-logs").andExpect(jsonPath("$.length()").value(0));
        send(owner, HttpMethod.PUT, today, "{\"rating\": 3}").andExpect(status().isOk());
    }

    @Test
    void calendarEventsAreIsolated() throws Exception {

        int id = create(owner, "/api/calendar-events", EVENT.formatted("Dentist"));
        String path = "/api/calendar-events/" + id;

        get(other, "/api/calendar-events").andExpect(jsonPath("$.length()").value(0));
        send(other, HttpMethod.PUT, path, EVENT.formatted("Changed"))
                .andExpect(status().isNotFound());
        send(other, HttpMethod.DELETE, path, null).andExpect(status().isNotFound());

        get(owner, "/api/calendar-events")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].eventText").value("Dentist"))
                .andExpect(jsonPath("$[0].workspaceId").doesNotExist());

        send(owner, HttpMethod.PUT, path, EVENT.formatted("Changed")).andExpect(status().isOk());
        get(owner, "/api/calendar-events")
                .andExpect(jsonPath("$[0].eventText").value("Changed"));
    }

    @Test
    void creatingWithAnExistingIdDoesNotOverwriteTheRecord() throws Exception {

        int eventId = create(owner, "/api/calendar-events", EVENT.formatted("Dentist"));
        int symptomId = create(owner, "/api/symptoms", SYMPTOM.formatted("Cramps"));

        // Neither the same session nor another one can overwrite by ID
        for (String token : new String[] {owner, other}) {
            assertNotEquals(eventId, create(token, "/api/calendar-events",
                    EVENT.formatted("Overwritten").replace("{", "{\"id\": " + eventId + ", ")));
            assertNotEquals(symptomId, create(token, "/api/symptoms",
                    SYMPTOM.formatted("Headache").replace("{", "{\"id\": " + symptomId + ", ")));
        }

        get(owner, "/api/calendar-events")
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.id == " + eventId + ")].eventText").value("Dentist"));
        get(owner, "/api/symptoms")
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.id == " + symptomId + ")].symptom").value("Cramps"));
    }

    @Test
    void cycleSetupIsIsolated() throws Exception {

        String setup = "{\"cycleLength\": %d, \"periodLength\": 6, \"lastPeriod\": \"2026-06-01\"}";

        send(owner, HttpMethod.POST, "/api/cycle", setup.formatted(33)).andExpect(status().isOk());

        // The other session still sees the defaults
        get(other, "/api/cycle").andExpect(jsonPath("$.cycleLength").value(28));

        send(other, HttpMethod.POST, "/api/cycle", setup.formatted(40)).andExpect(status().isOk());

        get(owner, "/api/cycle")
                .andExpect(jsonPath("$.cycleLength").value(33))
                .andExpect(jsonPath("$.workspaceId").doesNotExist());
        get(owner, "/api/prediction").andExpect(jsonPath("$.cycleLength").value(33));
        get(other, "/api/prediction").andExpect(jsonPath("$.cycleLength").value(40));
    }

    @Test
    void cycleHistoryIsIsolated() throws Exception {

        // The owner's active cycle is in GHOST, so "still late" would be valid
        int id = logStart(owner, TODAY.minusDays(50));
        String path = "/api/cycle-history/" + id;

        get(other, "/api/cycle-history").andExpect(jsonPath("$.length()").value(0));
        get(other, "/api/cycle-history/latest").andExpect(status().isNotFound());
        get(other, "/api/cycle-history/current").andExpect(status().isNotFound());
        get(other, path).andExpect(status().isNotFound());
        send(other, HttpMethod.POST, path + "/end", "{\"actualEndDate\": \"2026-05-14\"}")
                .andExpect(status().isNotFound());
        send(other, HttpMethod.POST, path + "/still-late", null).andExpect(status().isNotFound());
        send(other, HttpMethod.DELETE, path + "/end", null).andExpect(status().isNotFound());
        send(other, HttpMethod.DELETE, path, null).andExpect(status().isNotFound());

        get(owner, path)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.actualEndDate").isEmpty())
                .andExpect(jsonPath("$.lateConfirmedOn").isEmpty())
                .andExpect(jsonPath("$.workspaceId").doesNotExist());
    }

    @Test
    void startingAndUndoingACycleLeavesOtherSessionsUnchanged() throws Exception {

        int ownerCycle = logStart(owner, TODAY.minusDays(20));

        // Cycle numbers and the active cycle are separate in each session
        logStart(other, TODAY.minusDays(40));
        int otherLatest = logStart(other, TODAY.minusDays(10));
        get(other, "/api/cycle-history/latest").andExpect(jsonPath("$.cycleNumber").value(2));
        get(owner, "/api/cycle-history/current")
                .andExpect(jsonPath("$.id").value(ownerCycle))
                .andExpect(jsonPath("$.cycleNumber").value(1));

        // Undo reopens the other session's own previous cycle
        send(other, HttpMethod.DELETE, "/api/cycle-history/" + otherLatest, null)
                .andExpect(status().isOk());
        get(other, "/api/prediction").andExpect(
                jsonPath("$.cycleStartDate").value(TODAY.minusDays(40).toString()));
        get(owner, "/api/prediction").andExpect(
                jsonPath("$.cycleStartDate").value(TODAY.minusDays(20).toString()));
    }

    @Test
    void statisticsAndCalendarDaysUseOnlyTheSessionsOwnCycles() throws Exception {

        // Three completed 35-day cycles, enough to replace the 28-day fallback
        LocalDate start = TODAY.minusDays(110);
        for (int i = 0; i < 4; i++) {
            logStart(owner, start.plusDays(35L * i));
        }

        String days = "/api/calendar-days?from=" + start + "&to=" + start;

        get(owner, "/api/prediction").andExpect(jsonPath("$.cycleLength").value(35));
        get(owner, days).andExpect(jsonPath("$[0].periodDay").value(true));

        get(other, "/api/prediction").andExpect(jsonPath("$.cycleLength").value(28));
        get(other, days).andExpect(jsonPath("$[0].periodDay").value(false));
    }
}
