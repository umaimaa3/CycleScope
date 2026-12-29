package backend.repository;

import backend.model.SymptomLog;
import backend.model.DemoSession;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Repository tests against the cyclescope_test PostgreSQL database
// Each test runs in a transaction that is rolled back afterwards
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class SymptomLogRepositoryTest {

    private static final LocalDate LOG_DATE = LocalDate.of(2026, 6, 27);

    @Autowired
    private SymptomLogRepository symptomLogRepository;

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

    private void save(LocalDate logDate, String symptom, int intensity) {
        SymptomLog symptomLog = new SymptomLog(logDate, symptom, intensity);
        symptomLog.setWorkspaceId(workspaceId);
        symptomLogRepository.save(symptomLog);
    }

    @Test
    void findByWorkspaceIdAndLogDateReturnsOnlySymptomsOnThatDate() {

        save(LOG_DATE, "Cramps", 3);
        save(LOG_DATE, "Fatigue", 2);
        save(LOG_DATE.plusDays(1), "Headache", 4);

        // Read from the database rather than the persistence context
        entityManager.flush();
        entityManager.clear();

        List<SymptomLog> logs = symptomLogRepository.findByWorkspaceIdAndLogDate(workspaceId, LOG_DATE);

        assertEquals(2, logs.size());
        logs.forEach(log -> assertEquals(LOG_DATE, log.getLogDate()));
    }
}
