package backend.repository;

import backend.model.SymptomLog;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.time.LocalDate;
import java.util.List;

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
    private EntityManager entityManager;

    @Test
    void findByLogDateReturnsOnlySymptomsOnThatDate() {

        symptomLogRepository.save(new SymptomLog(LOG_DATE, "Cramps", 3));
        symptomLogRepository.save(new SymptomLog(LOG_DATE, "Fatigue", 2));
        symptomLogRepository.save(new SymptomLog(LOG_DATE.plusDays(1), "Headache", 4));

        // Read from the database rather than the persistence context
        entityManager.flush();
        entityManager.clear();

        List<SymptomLog> logs = symptomLogRepository.findByLogDate(LOG_DATE);

        assertEquals(2, logs.size());
        logs.forEach(log -> assertEquals(LOG_DATE, log.getLogDate()));
    }
}
