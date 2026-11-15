package backend.service;

import backend.exception.InvalidRequestException;
import backend.model.CycleData;
import backend.repository.CycleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Unit tests for cycle configuration validation, using a mocked repository
// and a fixed clock so no Spring context or database is required
@ExtendWith(MockitoExtension.class)
class CycleServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 20);

    @Mock
    private CycleRepository cycleRepository;

    private CycleService cycleService;

    @BeforeEach
    void createService() {

        Clock fixedClock = Clock.fixed(
                TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(),
                ZoneOffset.UTC
        );

        cycleService = new CycleService(cycleRepository, fixedClock);
    }

    // Stubs an empty configuration table and returns whatever is saved
    private void givenNoExistingConfiguration() {
        when(cycleRepository.findAll()).thenReturn(List.of());
        when(cycleRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @ParameterizedTest
    @CsvSource({
            "15, 1",   // minimum lengths
            "60, 15",  // maximum lengths
            "16, 15"   // period one day shorter than cycle
    })
    void validLengthsAreSaved(int cycleLength, int periodLength) {

        givenNoExistingConfiguration();

        CycleData saved = cycleService.saveCycleData(
                new CycleData(cycleLength, periodLength, TODAY.minusDays(3)));

        assertEquals(cycleLength, saved.getCycleLength());
        assertEquals(periodLength, saved.getPeriodLength());
        assertEquals(TODAY.minusDays(3), saved.getLastPeriod());
    }

    @ParameterizedTest
    @CsvSource({
            "14, 5",   // cycle too short
            "61, 5",   // cycle too long
            "0, 5",    // missing cycle length
            "28, 0",   // period too short
            "28, 16",  // period too long
            "15, 15"   // period not shorter than cycle
    })
    void invalidLengthsAreRejected(int cycleLength, int periodLength) {

        assertThrows(InvalidRequestException.class, () -> cycleService.saveCycleData(
                new CycleData(cycleLength, periodLength, TODAY.minusDays(3))));

        verify(cycleRepository, never()).save(any());
    }

    @Test
    void missingLastPeriodIsRejected() {

        assertThrows(InvalidRequestException.class,
                () -> cycleService.saveCycleData(new CycleData(28, 5, null)));

        verify(cycleRepository, never()).save(any());
    }

    @Test
    void futureLastPeriodIsRejected() {

        assertThrows(InvalidRequestException.class,
                () -> cycleService.saveCycleData(new CycleData(28, 5, TODAY.plusDays(1))));

        verify(cycleRepository, never()).save(any());
    }

    @Test
    void todayIsAcceptedAsLastPeriod() {

        givenNoExistingConfiguration();

        CycleData saved = cycleService.saveCycleData(new CycleData(28, 5, TODAY));

        assertEquals(TODAY, saved.getLastPeriod());
    }

    @Test
    void existingConfigurationIsUpdatedRatherThanDuplicated() {

        CycleData existing = new CycleData(28, 5, TODAY.minusDays(30));

        when(cycleRepository.findAll()).thenReturn(List.of(existing));
        when(cycleRepository.save(existing)).thenReturn(existing);

        cycleService.saveCycleData(new CycleData(30, 6, TODAY.minusDays(2)));

        assertEquals(30, existing.getCycleLength());
        assertEquals(6, existing.getPeriodLength());
        assertEquals(TODAY.minusDays(2), existing.getLastPeriod());
    }
}
