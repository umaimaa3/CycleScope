package backend.service;

import backend.model.CycleHistory;
import backend.model.CycleStatus;
import backend.repository.CycleHistoryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Unit tests for recording period starts, using a mocked repository
// so no Spring context or database is required
@ExtendWith(MockitoExtension.class)
class CycleHistoryServiceTest {

    private static final LocalDate ACTIVE_START = LocalDate.of(2026, 10, 1);

    @Mock
    private CycleHistoryRepository cycleHistoryRepository;

    @InjectMocks
    private CycleHistoryService cycleHistoryService;

    // Stubs an existing active cycle that is also the latest recorded cycle
    private CycleHistory givenLatestActiveCycle() {

        CycleHistory activeCycle = new CycleHistory(1, ACTIVE_START);

        when(cycleHistoryRepository.findTopByOrderByCycleNumberDesc())
                .thenReturn(Optional.of(activeCycle));

        return activeCycle;
    }

    // Asserts that a rejected start left the existing cycle unchanged
    private void assertUnchanged(CycleHistory activeCycle) {
        assertEquals(CycleStatus.ACTIVE, activeCycle.getStatus());
        assertNull(activeCycle.getActualCycleLength());
    }

    @Test
    void nullStartDateIsRejected() {

        Optional<CycleHistory> result = cycleHistoryService.recordPeriodStart(null);

        assertTrue(result.isEmpty());
        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void sameDayStartIsRejected() {

        CycleHistory activeCycle = givenLatestActiveCycle();

        Optional<CycleHistory> result = cycleHistoryService.recordPeriodStart(ACTIVE_START);

        assertTrue(result.isEmpty());
        assertUnchanged(activeCycle);
        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void earlierStartIsRejected() {

        CycleHistory activeCycle = givenLatestActiveCycle();

        Optional<CycleHistory> result =
                cycleHistoryService.recordPeriodStart(ACTIVE_START.minusDays(11));

        assertTrue(result.isEmpty());
        assertUnchanged(activeCycle);
        verify(cycleHistoryRepository, never()).save(any());
    }

    @Test
    void nextDayStartCompletesPreviousCycleAndCreatesNextActiveCycle() {

        CycleHistory activeCycle = givenLatestActiveCycle();

        when(cycleHistoryRepository.findByStatus(CycleStatus.ACTIVE))
                .thenReturn(Optional.of(activeCycle));

        Optional<CycleHistory> result =
                cycleHistoryService.recordPeriodStart(ACTIVE_START.plusDays(1));

        assertTrue(result.isPresent());

        CycleHistory newCycle = result.get();
        assertEquals(2, newCycle.getCycleNumber());
        assertEquals(ACTIVE_START.plusDays(1), newCycle.getActualStartDate());
        assertEquals(CycleStatus.ACTIVE, newCycle.getStatus());

        assertEquals(CycleStatus.COMPLETED, activeCycle.getStatus());
        assertEquals(1, activeCycle.getActualCycleLength());

        verify(cycleHistoryRepository).save(activeCycle);
        verify(cycleHistoryRepository).save(newCycle);
    }

    @Test
    void firstCycleEverIsCreatedAsActiveCycleOne() {

        when(cycleHistoryRepository.findTopByOrderByCycleNumberDesc())
                .thenReturn(Optional.empty());
        when(cycleHistoryRepository.findByStatus(CycleStatus.ACTIVE))
                .thenReturn(Optional.empty());

        Optional<CycleHistory> result = cycleHistoryService.recordPeriodStart(ACTIVE_START);

        assertTrue(result.isPresent());

        CycleHistory newCycle = result.get();
        assertEquals(1, newCycle.getCycleNumber());
        assertEquals(ACTIVE_START, newCycle.getActualStartDate());
        assertEquals(CycleStatus.ACTIVE, newCycle.getStatus());

        verify(cycleHistoryRepository, times(1)).save(any());
    }
}
