package backend.prediction.service;

import backend.exception.InvalidRequestException;
import backend.model.CycleData;
import backend.model.CycleHistory;
import backend.model.CycleStatus;
import backend.prediction.dto.CalendarDayDTO;
import backend.service.CycleHistoryService;
import backend.service.CycleService;
import backend.service.HistoricalStatisticsService;
import backend.workspace.VisitorClock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

// Unit tests for the calendar-day rules (PROJECT_SPEC.md Section 4, "Calendar").
// The real PredictionService is used with mocked data, so projections are
// calculated exactly as GET /api/prediction calculates them
@ExtendWith(MockitoExtension.class)
class CalendarDayServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    @Mock
    private CycleService cycleService;

    @Mock
    private CycleHistoryService cycleHistoryService;

    @Mock
    private HistoricalStatisticsService historicalStatisticsService;

    private final List<CycleHistory> cycles = new ArrayList<>();

    private CalendarDayService calendarDayService() {

        Clock fixedClock = Clock.fixed(
                TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(),
                ZoneOffset.UTC
        );

        PredictionService predictionService = new PredictionService(
                cycleService, cycleHistoryService, historicalStatisticsService, new VisitorClock(fixedClock));

        return new CalendarDayService(cycleHistoryService, predictionService, new VisitorClock(fixedClock));
    }

    // Predicted lengths 28 and 5; the setup date is used only without history
    private void givenPredictionInputs(LocalDate lastPeriod) {

        when(cycleService.getCycleData()).thenReturn(new CycleData(28, 5, lastPeriod));
        when(historicalStatisticsService.getPredictedCycleLength()).thenReturn(28);
        when(historicalStatisticsService.getPredictedPeriodLength()).thenReturn(5);
        when(cycleHistoryService.getAllCycles()).thenReturn(cycles);

        Optional<CycleHistory> active = cycles.stream()
                .filter(cycle -> cycle.getStatus() == CycleStatus.ACTIVE)
                .findFirst();
        when(cycleHistoryService.getCurrentCycle()).thenReturn(active);
    }

    private CycleHistory completedCycle(int number, LocalDate start, int length, LocalDate end) {

        CycleHistory cycle = new CycleHistory(number, start);
        cycle.setStatus(CycleStatus.COMPLETED);
        cycle.setActualCycleLength(length);
        cycle.setActualEndDate(end);
        if (end != null) {
            cycle.setActualPeriodLength((int) (end.toEpochDay() - start.toEpochDay()) + 1);
        }
        cycles.add(cycle);
        return cycle;
    }

    private CycleHistory activeCycle(int number, LocalDate start) {

        CycleHistory cycle = new CycleHistory(number, start);
        cycles.add(cycle);
        return cycle;
    }

    private static CalendarDayDTO on(List<CalendarDayDTO> days, LocalDate date) {

        return days.stream()
                .filter(day -> day.date().equals(date))
                .findFirst()
                .orElseThrow();
    }

    private static void assertDay(CalendarDayDTO day, String phase, boolean phaseProjected,
                                  boolean periodDay, boolean periodProjected, boolean lateDay) {

        assertEquals(phase, day.phase(), "phase on " + day.date());
        assertEquals(phaseProjected, day.phaseProjected(), "phaseProjected on " + day.date());
        assertEquals(periodDay, day.periodDay(), "periodDay on " + day.date());
        assertEquals(periodProjected, day.periodProjected(), "periodProjected on " + day.date());
        assertEquals(lateDay, day.lateDay(), "lateDay on " + day.date());
    }

    private static void assertEmpty(CalendarDayDTO day) {
        assertDay(day, null, false, false, false, false);
    }

    // Normal cycle: two completed cycles, then an active cycle on day 11.
    // Cycle 1: Jan 1, 30 days, period Jan 1-4. Cycle 2: Jan 31, 28 days, no end logged.
    // Cycle 3 (active): Feb 28, no end logged. Expected date Mar 28.
    private void givenNormalHistory() {
        completedCycle(1, LocalDate.of(2026, 1, 1), 30, LocalDate.of(2026, 1, 4));
        completedCycle(2, LocalDate.of(2026, 1, 31), 28, null);
        activeCycle(3, LocalDate.of(2026, 2, 28));
        givenPredictionInputs(LocalDate.of(2025, 12, 1));
    }

    @Test
    void completedCyclesAreConfirmedWithTheirActualLengths() {

        givenNormalHistory();

        List<CalendarDayDTO> days = calendarDayService()
                .getCalendarDays(LocalDate.of(2025, 12, 31), LocalDate.of(2026, 2, 1));

        // Before the first logged cycle
        assertEmpty(on(days, LocalDate.of(2025, 12, 31)));

        // Cycle 1: period through the logged end, phases from its own 4-day
        // period and 30-day length (ovulation on 0-based day 16)
        assertDay(on(days, LocalDate.of(2026, 1, 1)), "Menstrual", false, true, false, false);
        assertDay(on(days, LocalDate.of(2026, 1, 4)), "Menstrual", false, true, false, false);
        assertDay(on(days, LocalDate.of(2026, 1, 5)), "Follicular", false, false, false, false);
        assertDay(on(days, LocalDate.of(2026, 1, 17)), "Ovulation", false, false, false, false);
        assertDay(on(days, LocalDate.of(2026, 1, 30)), "Luteal", false, false, false, false);

        // Cycle 2 has no logged end: only the start day is a period day, and
        // its phases use the predicted period length
        assertDay(on(days, LocalDate.of(2026, 1, 31)), "Menstrual", false, true, false, false);
        assertDay(on(days, LocalDate.of(2026, 2, 1)), "Menstrual", false, false, false, false);
    }

    @Test
    void activeCycleWithoutALoggedEndHasProjectedPeriodDays() {

        givenNormalHistory();

        List<CalendarDayDTO> days = calendarDayService()
                .getCalendarDays(LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 14));

        assertDay(on(days, LocalDate.of(2026, 2, 28)), "Menstrual", false, true, false, false);
        assertDay(on(days, LocalDate.of(2026, 3, 1)), "Menstrual", false, true, true, false);
        assertDay(on(days, LocalDate.of(2026, 3, 4)), "Menstrual", false, true, true, false);
        assertDay(on(days, LocalDate.of(2026, 3, 5)), "Follicular", false, false, false, false);

        // Today is confirmed; the rest of the active cycle is projected
        assertDay(on(days, TODAY), "Follicular", false, false, false, false);
        assertDay(on(days, LocalDate.of(2026, 3, 11)), "Follicular", true, false, false, false);
        assertDay(on(days, LocalDate.of(2026, 3, 14)), "Ovulation", true, false, false, false);
    }

    @Test
    void futureDaysFollowTheProjections() {

        givenNormalHistory();
        CalendarDayService service = calendarDayService();

        // Projected cycles start Mar 28, Apr 25, and May 23
        List<CalendarDayDTO> march = service.getCalendarDays(
                LocalDate.of(2026, 3, 27), LocalDate.of(2026, 4, 2));

        assertDay(on(march, LocalDate.of(2026, 3, 27)), "Luteal", true, false, false, false);
        assertDay(on(march, LocalDate.of(2026, 3, 28)), "Menstrual", true, true, true, false);
        assertDay(on(march, LocalDate.of(2026, 4, 1)), "Menstrual", true, true, true, false);
        assertDay(on(march, LocalDate.of(2026, 4, 2)), "Follicular", true, false, false, false);

        // The last projected cycle ends on Jun 19; nothing after it
        List<CalendarDayDTO> june = service.getCalendarDays(
                LocalDate.of(2026, 6, 19), LocalDate.of(2026, 6, 20));

        assertDay(on(june, LocalDate.of(2026, 6, 19)), "Luteal", true, false, false, false);
        assertEmpty(on(june, LocalDate.of(2026, 6, 20)));
    }

    @Test
    void lateDaysAreMarkedAndTodayCanBeAProjectedPeriodDayWhenExtended() {

        // Active cycle started 32 days ago with a logged 4-day period:
        // EXTENDED, expected date 4 days ago
        LocalDate start = TODAY.minusDays(32);
        CycleHistory active = activeCycle(1, start);
        active.setActualEndDate(start.plusDays(3));
        active.setActualPeriodLength(4);
        givenPredictionInputs(LocalDate.of(2025, 12, 1));

        List<CalendarDayDTO> days = calendarDayService()
                .getCalendarDays(start, TODAY.plusDays(1));

        // Confirmed period through the logged end; phases use its 4-day length
        assertDay(on(days, start.plusDays(3)), "Menstrual", false, true, false, false);
        assertDay(on(days, start.plusDays(4)), "Follicular", false, false, false, false);

        // Late from the day after the expected date
        assertDay(on(days, TODAY.minusDays(4)), "Luteal", false, false, false, false);
        assertDay(on(days, TODAY.minusDays(3)), "Luteal", false, false, false, true);

        // In EXTENDED the next projected period starts today
        assertDay(on(days, TODAY), "Luteal", false, true, true, true);
        assertDay(on(days, TODAY.plusDays(1)), "Menstrual", true, true, true, false);
    }

    @Test
    void ghostShowsTheCurrentProjectedCycleFromItsStart() {

        // Started 50 days ago: GHOST. The pivot (expected date) was 22 days
        // ago and starts the projected cycle containing today; the next
        // projected period starts in 6 days
        activeCycle(1, TODAY.minusDays(50));
        givenPredictionInputs(LocalDate.of(2025, 12, 1));

        List<CalendarDayDTO> days = calendarDayService()
                .getCalendarDays(TODAY.minusDays(23), TODAY.minusDays(23).plusDays(41));

        // Before the current projected cycle: confirmed only
        assertDay(on(days, TODAY.minusDays(23)), "Luteal", false, false, false, false);

        // The current projected cycle, including its past days, is projected;
        // days after the expected date are still marked late
        assertDay(on(days, TODAY.minusDays(22)), "Menstrual", true, true, true, false);
        assertDay(on(days, TODAY.minusDays(21)), "Menstrual", true, true, true, true);
        assertDay(on(days, TODAY.minusDays(17)), "Follicular", true, false, false, true);
        assertDay(on(days, TODAY), "Luteal", true, false, false, true);

        // Future days follow the pivot timeline
        assertDay(on(days, TODAY.plusDays(5)), "Luteal", true, false, false, false);
        assertDay(on(days, TODAY.plusDays(6)), "Menstrual", true, true, true, false);
    }

    @Test
    void ghostCalendarMatchesTheProjectedCycleDayWhenTheProjectedPeriodStartedYesterday() {

        // Started 57 days ago with P = 28: the projected cycle containing
        // today started yesterday, so the projected cycle day is 2
        activeCycle(1, TODAY.minusDays(57));
        givenPredictionInputs(LocalDate.of(2025, 12, 1));

        Clock fixedClock = Clock.fixed(TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC);
        PredictionService predictionService = new PredictionService(
                cycleService, cycleHistoryService, historicalStatisticsService, new VisitorClock(fixedClock));
        CalendarDayService service =
                new CalendarDayService(cycleHistoryService, predictionService, new VisitorClock(fixedClock));

        assertEquals(2, predictionService.generateNextPrediction().getProjectedCycleDay());

        List<CalendarDayDTO> days = service.getCalendarDays(TODAY.minusDays(2), TODAY);

        assertDay(on(days, TODAY.minusDays(2)), "Luteal", false, false, false, true);
        assertDay(on(days, TODAY.minusDays(1)), "Menstrual", true, true, true, true);
        assertDay(on(days, TODAY), "Menstrual", true, true, true, true);
    }

    @Test
    void nothingIsProjectedWhileAStillLateAnswerIsInEffect() {

        CycleHistory active = activeCycle(1, TODAY.minusDays(50));
        active.setLateConfirmedOn(TODAY.minusDays(1));
        givenPredictionInputs(LocalDate.of(2025, 12, 1));

        List<CalendarDayDTO> days = calendarDayService()
                .getCalendarDays(TODAY, TODAY.plusDays(10));

        assertDay(on(days, TODAY), "Luteal", false, false, false, true);
        assertEmpty(on(days, TODAY.plusDays(1)));
        assertEmpty(on(days, TODAY.plusDays(6)));
    }

    @Test
    void withoutHistoryTheSetupDateStartsTheCycle() {

        givenPredictionInputs(TODAY.minusDays(5));

        List<CalendarDayDTO> days = calendarDayService()
                .getCalendarDays(TODAY.minusDays(6), TODAY);

        assertEmpty(on(days, TODAY.minusDays(6)));
        assertDay(on(days, TODAY.minusDays(5)), "Menstrual", false, true, false, false);
        assertDay(on(days, TODAY.minusDays(4)), "Menstrual", false, true, true, false);
    }

    @Test
    void returnsOneEntryPerDateInOrder() {

        givenNormalHistory();

        List<CalendarDayDTO> days = calendarDayService()
                .getCalendarDays(TODAY, TODAY.plusDays(41));

        assertEquals(42, days.size());
        assertEquals(TODAY, days.get(0).date());
        assertEquals(TODAY.plusDays(41), days.get(41).date());
    }

    @Test
    void invalidRangesAreRejected() {

        CalendarDayService service = calendarDayService();

        assertThrows(InvalidRequestException.class,
                () -> service.getCalendarDays(TODAY, TODAY.plusDays(42)));
        assertThrows(InvalidRequestException.class,
                () -> service.getCalendarDays(TODAY, TODAY.minusDays(1)));
        assertThrows(InvalidRequestException.class,
                () -> service.getCalendarDays(null, TODAY));
    }

    @Test
    void phaseIsNullOnlyWhenNothingIsKnown() {

        givenNormalHistory();

        List<CalendarDayDTO> days = calendarDayService()
                .getCalendarDays(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 11));

        assertTrue(days.stream().allMatch(day -> day.phase() != null));
        assertFalse(days.stream().anyMatch(CalendarDayDTO::lateDay));
        assertNull(CalendarDayDTO.empty(TODAY).phase());
    }

    @Test
    void calendarAndPredictionAgreeOnTodaysPhaseAfterAPeriodEndIsLogged() {

        // Day 4 with a logged 3-day period; the predicted period length is 5
        LocalDate start = TODAY.minusDays(3);
        CycleHistory active = activeCycle(1, start);
        active.setActualEndDate(TODAY.minusDays(1));
        active.setActualPeriodLength(3);
        givenPredictionInputs(LocalDate.of(2025, 12, 1));

        Clock fixedClock = Clock.fixed(TODAY.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC);
        PredictionService predictionService = new PredictionService(
                cycleService, cycleHistoryService, historicalStatisticsService, new VisitorClock(fixedClock));
        CalendarDayService service =
                new CalendarDayService(cycleHistoryService, predictionService, new VisitorClock(fixedClock));

        CalendarDayDTO today = on(service.getCalendarDays(start, TODAY.plusDays(26)), TODAY);

        assertEquals("Follicular", today.phase());
        assertEquals(predictionService.generateNextPrediction().getPhase(), today.phase());

        // The projected period after the expected date keeps the predicted 5 days
        List<CalendarDayDTO> next = service.getCalendarDays(start.plusDays(28), start.plusDays(33));
        assertTrue(on(next, start.plusDays(32)).periodDay());
        assertFalse(on(next, start.plusDays(33)).periodDay());
    }
}
