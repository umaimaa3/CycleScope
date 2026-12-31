package backend.integration;

import backend.model.DemoSession;
import backend.repository.DemoSessionRepository;
import backend.scenario.Scenario;
import backend.service.DemoSessionService;
import backend.workspace.WorkspaceInterceptor;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Checks session expiry through the real endpoints and the cyclescope_test
// database, with a clock that the tests move forward
// Each test runs in a transaction that is rolled back afterwards
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SessionExpiryIntegrationTest {

    private static final Instant START = Instant.parse("2026-06-30T12:00:00Z");
    private static final Duration JUST_UNDER_A_DAY = Duration.ofHours(24).minusSeconds(1);

    private static Instant now = START;

    @TestBean
    private Clock clock;

    static Clock clock() {
        return new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now;
            }
        };
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DemoSessionService demoSessionService;

    @Autowired
    private DemoSessionRepository demoSessionRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void resetClock() {
        now = START;
    }

    private DemoSession createSession() {
        return demoSessionService.createSession(Scenario.REGULAR);
    }

    private void expectStatus(DemoSession session, int expectedStatus) throws Exception {
        entityManager.clear();
        mockMvc.perform(get("/api/prediction")
                        .header(WorkspaceInterceptor.SESSION_HEADER, session.getToken()))
                .andExpect(status().is(expectedStatus));
    }

    private Instant lastActiveAt(DemoSession session) {
        entityManager.clear();
        return demoSessionRepository.findById(session.getId()).orElseThrow().getLastActiveAt();
    }

    private int rowsIn(String table, DemoSession session) {
        return jdbcClient.sql("SELECT count(*) FROM " + table + " WHERE workspace_id = :id")
                .param("id", session.getId())
                .query(Integer.class)
                .single();
    }

    @Test
    void sessionExpiresAfterADayWithoutActivity() throws Exception {

        DemoSession session = createSession();

        now = START.plus(Duration.ofHours(24));

        // Rejected even though the clean-up job has not run yet
        expectStatus(session, 410);
    }

    @Test
    void activityKeepsASessionAlive() throws Exception {

        DemoSession session = createSession();

        for (int i = 0; i < 3; i++) {
            now = now.plus(JUST_UNDER_A_DAY);
            expectStatus(session, 200);
        }

        now = now.plus(Duration.ofHours(24));
        expectStatus(session, 410);
    }

    @Test
    void activityIsRecordedAtMostEveryFiveMinutes() throws Exception {

        DemoSession session = createSession();

        now = START.plus(Duration.ofMinutes(4));
        expectStatus(session, 200);
        assertEquals(START, lastActiveAt(session));

        now = START.plus(Duration.ofMinutes(5));
        expectStatus(session, 200);
        assertEquals(now, lastActiveAt(session));
    }

    @Test
    void cleanUpDeletesOnlyExpiredSessionsAndTheirData() throws Exception {

        List<String> tables = List.of("cycle_data", "cycle_history", "symptom_log",
                "energy_log", "calendar_event");
        DemoSession expired = createSession();

        now = START.plusSeconds(1);
        DemoSession active = createSession();

        now = START.plus(Duration.ofHours(24));
        demoSessionService.deleteExpiredSessions();
        entityManager.clear();

        assertFalse(demoSessionRepository.existsById(expired.getId()));
        assertTrue(demoSessionRepository.existsById(active.getId()));

        for (String table : tables) {
            assertEquals(0, rowsIn(table, expired), table);
            assertTrue(rowsIn(table, active) > 0, table);
        }

        expectStatus(expired, 410);
        expectStatus(active, 200);
    }
}
