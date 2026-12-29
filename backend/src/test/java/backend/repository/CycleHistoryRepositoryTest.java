package backend.repository;

import backend.model.CycleHistory;
import backend.model.CycleStatus;
import backend.model.DemoSession;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Repository tests against the cyclescope_test PostgreSQL database
// Each test runs in a transaction that is rolled back afterwards
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CycleHistoryRepositoryTest {

    @Autowired
    private CycleHistoryRepository cycleHistoryRepository;

    @Autowired
    private DemoSessionRepository demoSessionRepository;

    @Autowired
    private EntityManager entityManager;

    private Long workspaceId;

    @BeforeEach
    void createWorkspace() {
        workspaceId = demoSessionRepository.save(
                new DemoSession(UUID.randomUUID(), Instant.now())).getId();
    }

    private CycleHistory cycle(int cycleNumber, CycleStatus status) {

        CycleHistory cycle = new CycleHistory(
                cycleNumber,
                LocalDate.of(2026, 1, 1).plusDays(cycleNumber * 28L)
        );

        cycle.setStatus(status);
        cycle.setWorkspaceId(workspaceId);

        return cycle;
    }

    // Writes pending changes and clears the persistence context, so the
    // next read comes from the database rather than from memory
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void aWorkspaceCannotHaveTwoActiveCycles() {

        cycleHistoryRepository.saveAndFlush(cycle(1, CycleStatus.ACTIVE));

        assertThrows(DataIntegrityViolationException.class, () ->
                cycleHistoryRepository.saveAndFlush(cycle(2, CycleStatus.ACTIVE)));
    }

    @Test
    void anomalyFlagIsPersisted() {

        CycleHistory anomalous = cycle(1, CycleStatus.COMPLETED);
        anomalous.setAnomaly(true);
        CycleHistory normal = cycle(2, CycleStatus.COMPLETED);

        Long anomalousId = cycleHistoryRepository.save(anomalous).getId();
        Long normalId = cycleHistoryRepository.save(normal).getId();
        flushAndClear();

        assertTrue(cycleHistoryRepository.findById(anomalousId).orElseThrow().isAnomaly());
        assertFalse(cycleHistoryRepository.findById(normalId).orElseThrow().isAnomaly());
    }

    @Test
    void lateAnswerAndUncertainStartArePersisted() {

        CycleHistory answered = cycle(1, CycleStatus.ACTIVE);
        answered.setLateConfirmedOn(LocalDate.of(2026, 3, 10));
        answered.setStartDateUncertain(true);
        CycleHistory unanswered = cycle(2, CycleStatus.COMPLETED);

        Long answeredId = cycleHistoryRepository.save(answered).getId();
        Long unansweredId = cycleHistoryRepository.save(unanswered).getId();
        flushAndClear();

        CycleHistory answeredRead = cycleHistoryRepository.findById(answeredId).orElseThrow();
        CycleHistory unansweredRead = cycleHistoryRepository.findById(unansweredId).orElseThrow();

        assertEquals(LocalDate.of(2026, 3, 10), answeredRead.getLateConfirmedOn());
        assertTrue(answeredRead.isStartDateUncertain());
        assertNull(unansweredRead.getLateConfirmedOn());
        assertFalse(unansweredRead.isStartDateUncertain());
    }

    @Test
    void findAllByWorkspaceIdAndStatusReturnsOnlyCompletedCycles() {

        cycleHistoryRepository.save(cycle(1, CycleStatus.COMPLETED));
        cycleHistoryRepository.save(cycle(2, CycleStatus.COMPLETED));
        cycleHistoryRepository.save(cycle(3, CycleStatus.ACTIVE));
        flushAndClear();

        List<CycleHistory> completed =
                cycleHistoryRepository.findAllByWorkspaceIdAndStatus(workspaceId, CycleStatus.COMPLETED);

        assertEquals(2, completed.size());
        assertTrue(completed.stream()
                .allMatch(cycle -> cycle.getStatus() == CycleStatus.COMPLETED));
    }
}
