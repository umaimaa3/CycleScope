package backend.service;

import backend.dto.SymptomLogRequest;
import backend.exception.InvalidRequestException;
import backend.exception.NotFoundException;
import backend.model.SymptomLog;
import backend.repository.SymptomLogRepository;
import backend.workspace.CurrentWorkspace;
import backend.workspace.VisitorClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Unit tests for symptom log validation, using a mocked repository
// and a fixed clock so no Spring context or database is required
@ExtendWith(MockitoExtension.class)
class SymptomLogServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 20);
    private static final Long WORKSPACE_ID = 3L;

    @Mock
    private SymptomLogRepository symptomLogRepository;

    private SymptomLogService symptomLogService;

    @BeforeEach
    void createService() {

        Clock fixedClock = Clock.fixed(
                TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(),
                ZoneOffset.UTC
        );

        symptomLogService = new SymptomLogService(symptomLogRepository, new VisitorClock(fixedClock), workspace());
    }

    // The workspace every query in these tests must be limited to
    private static CurrentWorkspace workspace() {
        CurrentWorkspace workspace = new CurrentWorkspace();
        workspace.setId(WORKSPACE_ID);
        return workspace;
    }

    private SymptomLog savedSymptom() {
        ArgumentCaptor<SymptomLog> captor = ArgumentCaptor.forClass(SymptomLog.class);
        verify(symptomLogRepository).save(captor.capture());
        return captor.getValue();
    }

    private void assertRejected(SymptomLogRequest request) {

        assertThrows(InvalidRequestException.class,
                () -> symptomLogService.addSymptom(request));

        verify(symptomLogRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 5})
    void validSymptomIsSaved(int intensity) {

        symptomLogService.addSymptom(new SymptomLogRequest(TODAY, "Cramps", intensity));

        SymptomLog saved = savedSymptom();
        assertEquals(TODAY, saved.getLogDate());
        assertEquals("Cramps", saved.getSymptom());
        assertEquals(intensity, saved.getIntensity());
        assertEquals(WORKSPACE_ID, saved.getWorkspaceId());
    }

    @Test
    void positiveSymptomIsSaved() {

        symptomLogService.addSymptom(new SymptomLogRequest(TODAY, "Focused", 4));

        assertEquals("Focused", savedSymptom().getSymptom());
    }

    @Test
    void missingIntensityIsAllowed() {

        symptomLogService.addSymptom(
                new SymptomLogRequest(TODAY.minusDays(1), "Fatigue", null));

        assertNull(savedSymptom().getIntensity());
    }

    @Test
    void missingDateIsRejected() {
        assertRejected(new SymptomLogRequest(null, "Cramps", 3));
    }

    @Test
    void futureDateIsRejected() {
        assertRejected(new SymptomLogRequest(TODAY.plusDays(1), "Cramps", 3));
    }

    @Test
    void blankSymptomIsRejected() {
        assertRejected(new SymptomLogRequest(TODAY, "  ", 3));
    }

    @Test
    void missingSymptomIsRejected() {
        assertRejected(new SymptomLogRequest(TODAY, null, 3));
    }

    @Test
    void unlistedSymptomIsRejected() {
        assertRejected(new SymptomLogRequest(TODAY, "My own words", 3));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 6})
    void intensityOutsideScaleIsRejected(int intensity) {
        assertRejected(new SymptomLogRequest(TODAY, "Cramps", intensity));
    }

    @Test
    void deletingMissingSymptomIsNotFound() {

        when(symptomLogRepository.findByIdAndWorkspaceId(7L, WORKSPACE_ID))
                .thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> symptomLogService.deleteSymptom(7L));

        verify(symptomLogRepository, never()).delete(any());
    }

    @Test
    void deletingExistingSymptomDeletesIt() {

        SymptomLog existing = new SymptomLog(TODAY, "Cramps", 3);

        when(symptomLogRepository.findByIdAndWorkspaceId(7L, WORKSPACE_ID))
                .thenReturn(Optional.of(existing));

        symptomLogService.deleteSymptom(7L);

        verify(symptomLogRepository).delete(existing);
    }
}
