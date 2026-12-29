package backend.integration;

import backend.model.CalendarEvent;
import backend.model.CycleHistory;
import backend.model.CycleStatus;
import backend.model.DemoSession;
import backend.repository.CalendarEventRepository;
import backend.repository.CycleHistoryRepository;
import backend.repository.DemoSessionRepository;
import backend.workspace.WorkspaceInterceptor;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Runs the cycle lifecycle through the real HTTP endpoints, services, and
// the cyclescope_test PostgreSQL database, with a fixed "today"
// Each test runs in a transaction that is rolled back afterwards, and the
// persistence context is cleared before each check, so values are read
// back from the database rather than from memory
// With no cycle setup saved, the predicted lengths fall back to 28 and 5,
// so a cycle is anomalous from 28 + 15 = 43 days
@SpringBootTest
@Transactional
class CycleLifecycleIntegrationTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 30);
    private static final LocalDate FIRST_START = LocalDate.of(2026, 3, 1);

    @TestBean
    private Clock clock;

    static Clock clock() {
        return Clock.fixed(
                TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(),
                ZoneId.systemDefault());
    }

    @Autowired
    private WebApplicationContext webApplicationContext;

    // Sends the demo session header with every request
    private MockMvc mockMvc;

    private Long workspaceId;

    @Autowired
    private CycleHistoryRepository cycleHistoryRepository;

    @Autowired
    private CalendarEventRepository calendarEventRepository;

    @Autowired
    private DemoSessionRepository demoSessionRepository;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void startWithAnEmptyWorkspace() {

        DemoSession session = demoSessionRepository.save(
                new DemoSession(UUID.randomUUID(), Instant.now()));
        workspaceId = session.getId();

        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .defaultRequest(get("/").header(
                        WorkspaceInterceptor.SESSION_HEADER, session.getToken()))
                .build();

        flushAndClear();
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private ResultActions logStart(LocalDate date) throws Exception {
        return mockMvc.perform(post("/api/cycle-history/start")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"actualStartDate\": \"" + date + "\"}"));
    }

    private ResultActions logEnd(Long id, LocalDate date) throws Exception {
        return mockMvc.perform(post("/api/cycle-history/" + id + "/end")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"actualEndDate\": \"" + date + "\"}"));
    }

    private CycleHistory activeCycle() {
        flushAndClear();
        return cycleHistoryRepository
                .findByWorkspaceIdAndStatus(workspaceId, CycleStatus.ACTIVE).orElseThrow();
    }

    private CycleHistory reload(Long id) {
        flushAndClear();
        return cycleHistoryRepository.findById(id).orElseThrow();
    }

    @Test
    void startEndNextStartUndoAndClearEnd() throws Exception {

        CalendarEvent event = new CalendarEvent(LocalDate.of(2026, 3, 3), "Dentist");
        event.setWorkspaceId(workspaceId);
        calendarEventRepository.save(event);

        logStart(FIRST_START).andExpect(status().isOk());
        Long firstId = activeCycle().getId();

        logEnd(firstId, FIRST_START.plusDays(4)).andExpect(status().isOk());
        assertEquals(5, reload(firstId).getActualPeriodLength());

        // The next start completes the first cycle and creates a new active one
        logStart(FIRST_START.plusDays(28)).andExpect(status().isOk());
        CycleHistory first = reload(firstId);
        CycleHistory second = activeCycle();
        assertEquals(CycleStatus.COMPLETED, first.getStatus());
        assertEquals(28, first.getActualCycleLength());
        assertFalse(first.isAnomaly());
        assertEquals(2, second.getCycleNumber());

        // Undo deletes the second cycle and reopens the first, keeping its end
        mockMvc.perform(delete("/api/cycle-history/" + second.getId()))
                .andExpect(status().isOk());
        flushAndClear();
        assertFalse(cycleHistoryRepository.existsById(second.getId()));
        first = activeCycle();
        assertEquals(firstId, first.getId());
        assertNull(first.getActualCycleLength());
        assertEquals(FIRST_START.plusDays(4), first.getActualEndDate());

        // Clearing the end removes the end date and the logged period length
        mockMvc.perform(delete("/api/cycle-history/" + firstId + "/end"))
                .andExpect(status().isOk());
        first = reload(firstId);
        assertNull(first.getActualEndDate());
        assertNull(first.getActualPeriodLength());

        // Calendar events are not touched by any of this
        List<CalendarEvent> events = calendarEventRepository.findAllByWorkspaceId(workspaceId);
        assertEquals(1, events.size());
        assertEquals(event.getId(), events.get(0).getId());
        assertEquals(LocalDate.of(2026, 3, 3), events.get(0).getEventDate());
        assertEquals("Dentist", events.get(0).getEventText());
    }

    @Test
    void undoingTheOnlyCycleLeavesNoHistory() throws Exception {

        logStart(FIRST_START).andExpect(status().isOk());
        Long id = activeCycle().getId();

        mockMvc.perform(delete("/api/cycle-history/" + id)).andExpect(status().isOk());

        flushAndClear();
        assertEquals(0, cycleHistoryRepository.findAllByWorkspaceId(workspaceId).size());
    }

    @Test
    void correctionsOnACompletedCycleAreRejected() throws Exception {

        logStart(FIRST_START).andExpect(status().isOk());
        Long firstId = activeCycle().getId();
        logStart(FIRST_START.plusDays(28)).andExpect(status().isOk());

        mockMvc.perform(delete("/api/cycle-history/" + firstId))
                .andExpect(status().isConflict());
        mockMvc.perform(delete("/api/cycle-history/" + firstId + "/end"))
                .andExpect(status().isConflict());

        flushAndClear();
        assertEquals(2, cycleHistoryRepository.findAllByWorkspaceId(workspaceId).size());
    }

    @Test
    void earlyStartAtTheMinimumCycleLengthIsAccepted() throws Exception {

        logStart(FIRST_START).andExpect(status().isOk());
        Long firstId = activeCycle().getId();

        logStart(FIRST_START.plusDays(15)).andExpect(status().isOk());

        CycleHistory first = reload(firstId);
        assertEquals(15, first.getActualCycleLength());
        assertFalse(first.isAnomaly());
    }

    @Test
    void earlyStartReplacesTheProjection() throws Exception {

        // 20 days into a cycle predicted to last 28, the next period starts today
        logStart(TODAY.minusDays(20)).andExpect(status().isOk());
        logStart(TODAY).andExpect(status().isOk());

        mockMvc.perform(get("/api/prediction"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cycleStartDate").value(TODAY.toString()))
                .andExpect(jsonPath("$.cycleDay").value(1))
                .andExpect(jsonPath("$.predictionState").value("NORMAL"))
                .andExpect(jsonPath("$.expectedStartDate").value(TODAY.plusDays(28).toString()));
    }

    @Test
    void lateCycleStaysActiveAfterTheExpectedDate() throws Exception {

        // Day 41 of a cycle predicted to last 28: past the expected date,
        // before the Ghost threshold
        logStart(TODAY.minusDays(40)).andExpect(status().isOk());

        mockMvc.perform(get("/api/prediction"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.predictionState").value("EXTENDED"))
                .andExpect(jsonPath("$.cycleDay").value(41));

        assertEquals(TODAY.minusDays(40), activeCycle().getActualStartDate());
        assertEquals(1, cycleHistoryRepository.findAllByWorkspaceId(workspaceId).size());
    }

    @Test
    void startsInsideTheCurrentPeriodOrBeforeTheMinimumAreRejected() throws Exception {

        logStart(FIRST_START).andExpect(status().isOk());

        // Inside the predicted 5-day period
        logStart(FIRST_START.plusDays(4))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "This date is part of the current period. "
                                + "Log it as the period end instead."));

        // After the period, but under 15 days after the start
        logStart(FIRST_START.plusDays(14)).andExpect(status().isBadRequest());

        flushAndClear();
        assertEquals(1, cycleHistoryRepository.findAllByWorkspaceId(workspaceId).size());
        assertEquals(FIRST_START, activeCycle().getActualStartDate());
    }

    @Test
    void lateStartOneDayBeforeTheGhostThresholdIsNotAnomalous() throws Exception {

        logStart(FIRST_START).andExpect(status().isOk());
        Long firstId = activeCycle().getId();

        logStart(FIRST_START.plusDays(42)).andExpect(status().isOk());

        CycleHistory first = reload(firstId);
        assertEquals(42, first.getActualCycleLength());
        assertFalse(first.isAnomaly());
    }

    @Test
    void lateStartAtTheGhostThresholdIsAnomalousAndUndoClearsIt() throws Exception {

        logStart(FIRST_START).andExpect(status().isOk());
        Long firstId = activeCycle().getId();

        logStart(FIRST_START.plusDays(43)).andExpect(status().isOk());
        CycleHistory first = reload(firstId);
        assertEquals(43, first.getActualCycleLength());
        assertTrue(first.isAnomaly());

        mockMvc.perform(delete("/api/cycle-history/" + activeCycle().getId()))
                .andExpect(status().isOk());

        first = reload(firstId);
        assertEquals(CycleStatus.ACTIVE, first.getStatus());
        assertFalse(first.isAnomaly());
    }

    @Test
    void anomalousCycleIsLeftOutOfTheNextPrediction() throws Exception {

        // Three regular 30-day cycles, then one anomalous 60-day cycle
        LocalDate start = LocalDate.of(2026, 1, 1);
        for (int length : new int[] {30, 30, 30, 60}) {
            logStart(start).andExpect(status().isOk());
            start = start.plusDays(length);
        }
        logStart(start).andExpect(status().isOk());

        flushAndClear();
        List<CycleHistory> completed =
                cycleHistoryRepository.findAllByWorkspaceIdAndStatus(
                        workspaceId, CycleStatus.COMPLETED);
        assertEquals(4, completed.size());
        assertEquals(1, completed.stream().filter(CycleHistory::isAnomaly).count());

        // The prediction uses only the three regular cycles
        mockMvc.perform(get("/api/prediction"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cycleLength").value(30))
                .andExpect(jsonPath("$.cycleStartDate").value(start.toString()));
    }
}
