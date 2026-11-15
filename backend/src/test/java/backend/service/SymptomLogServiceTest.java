package backend.service;

import backend.exception.InvalidRequestException;
import backend.exception.NotFoundException;
import backend.model.SymptomLog;
import backend.repository.SymptomLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Unit tests for symptom log validation, using a mocked repository
// and a fixed clock so no Spring context or database is required
@ExtendWith(MockitoExtension.class)
class SymptomLogServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 20);

    @Mock
    private SymptomLogRepository symptomLogRepository;

    private SymptomLogService symptomLogService;

    @BeforeEach
    void createService() {

        Clock fixedClock = Clock.fixed(
                TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(),
                ZoneOffset.UTC
        );

        symptomLogService = new SymptomLogService(symptomLogRepository, fixedClock);
    }

    private void assertRejected(SymptomLog symptomLog) {

        assertThrows(InvalidRequestException.class,
                () -> symptomLogService.addSymptom(symptomLog));

        verify(symptomLogRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 5})
    void validSymptomIsSaved(int intensity) {

        SymptomLog symptomLog = new SymptomLog(TODAY, "Cramps", intensity);

        symptomLogService.addSymptom(symptomLog);

        verify(symptomLogRepository).save(symptomLog);
    }

    @Test
    void missingIntensityIsAllowed() {

        SymptomLog symptomLog = new SymptomLog(TODAY.minusDays(1), "Fatigue", null);

        symptomLogService.addSymptom(symptomLog);

        verify(symptomLogRepository).save(symptomLog);
    }

    @Test
    void missingDateIsRejected() {
        assertRejected(new SymptomLog(null, "Cramps", 3));
    }

    @Test
    void futureDateIsRejected() {
        assertRejected(new SymptomLog(TODAY.plusDays(1), "Cramps", 3));
    }

    @Test
    void blankSymptomIsRejected() {
        assertRejected(new SymptomLog(TODAY, "  ", 3));
    }

    @Test
    void missingSymptomIsRejected() {
        assertRejected(new SymptomLog(TODAY, null, 3));
    }

    @Test
    void overlyLongSymptomIsRejected() {
        assertRejected(new SymptomLog(TODAY, "x".repeat(256), 3));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 6})
    void intensityOutsideScaleIsRejected(int intensity) {
        assertRejected(new SymptomLog(TODAY, "Cramps", intensity));
    }

    @Test
    void deletingMissingSymptomIsNotFound() {

        when(symptomLogRepository.existsById(7L)).thenReturn(false);

        assertThrows(NotFoundException.class, () -> symptomLogService.deleteSymptom(7L));

        verify(symptomLogRepository, never()).deleteById(anyLong());
    }

    @Test
    void deletingExistingSymptomDeletesIt() {

        when(symptomLogRepository.existsById(7L)).thenReturn(true);

        symptomLogService.deleteSymptom(7L);

        verify(symptomLogRepository).deleteById(7L);
    }
}
