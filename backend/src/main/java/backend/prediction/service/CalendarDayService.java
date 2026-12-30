package backend.prediction.service;

import backend.exception.InvalidRequestException;
import backend.model.CycleHistory;
import backend.model.CycleStatus;
import backend.prediction.dto.CalendarDayDTO;
import backend.prediction.dto.CyclePredictionDTO;
import backend.prediction.dto.ProjectedCycleDTO;
import backend.prediction.engine.PredictionEngine;
import backend.prediction.engine.PredictionState;
import backend.service.CycleHistoryService;
import backend.workspace.VisitorClock;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

// Builds per-day cycle information for the calendar from confirmed cycle
// history and the current prediction, so the frontend calculates nothing.
// Rules are in PROJECT_SPEC.md Section 4, "Calendar". Performs no writes.
@Service
public class CalendarDayService {

    // Enough for one month grid, including days from neighbouring months
    public static final int MAX_DAYS_PER_REQUEST = 42;

    private final CycleHistoryService cycleHistoryService;
    private final PredictionService predictionService;
    private final VisitorClock visitorClock;

    public CalendarDayService(
            CycleHistoryService cycleHistoryService,
            PredictionService predictionService,
            VisitorClock visitorClock) {
        this.cycleHistoryService = cycleHistoryService;
        this.predictionService = predictionService;
        this.visitorClock = visitorClock;
    }

    // Returns one entry per date from "from" to "to", inclusive
    public List<CalendarDayDTO> getCalendarDays(LocalDate from, LocalDate to) {

        validateRange(from, to);

        LocalDate today = visitorClock.today();

        List<CycleHistory> completedCycles = cycleHistoryService.getAllCycles()
                .stream()
                .filter(cycle -> cycle.getStatus() == CycleStatus.COMPLETED)
                .sorted(Comparator.comparing(CycleHistory::getActualStartDate))
                .toList();

        Optional<CycleHistory> activeCycle = cycleHistoryService.getCurrentCycle();

        // The prediction's cycle start is the active cycle's start, or
        // CycleData.lastPeriod when no history exists
        CyclePredictionDTO prediction = predictionService.generateNextPrediction();

        List<CalendarDayDTO> days = new ArrayList<>();

        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            days.add(buildDay(date, today, completedCycles, activeCycle, prediction));
        }

        return days;
    }

    private void validateRange(LocalDate from, LocalDate to) {

        if (from == null || to == null) {
            throw new InvalidRequestException("from and to are required.");
        }

        if (from.isAfter(to)) {
            throw new InvalidRequestException("from cannot be after to.");
        }

        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS_PER_REQUEST) {
            throw new InvalidRequestException(
                    "A request can cover at most " + MAX_DAYS_PER_REQUEST + " days.");
        }
    }

    private CalendarDayDTO buildDay(
            LocalDate date,
            LocalDate today,
            List<CycleHistory> completedCycles,
            Optional<CycleHistory> activeCycle,
            CyclePredictionDTO prediction) {

        Optional<CycleHistory> completedCycle = findCompletedCycleContaining(completedCycles, date);

        if (completedCycle.isPresent()) {
            return completedCycleDay(date, completedCycle.get(), prediction.getPeriodLength());
        }

        LocalDate cycleStart = prediction.getCycleStartDate();

        // Before the first logged cycle (or the setup date with no history)
        if (cycleStart == null || date.isBefore(cycleStart)) {
            return CalendarDayDTO.empty(date);
        }

        if (!date.isAfter(today)) {
            return activeCycleDay(date, today, cycleStart, activeCycle, prediction);
        }

        return futureDay(date, cycleStart, activeCycle, prediction);
    }

    // A completed cycle covers its start up to the day before the next start
    private Optional<CycleHistory> findCompletedCycleContaining(
            List<CycleHistory> completedCycles,
            LocalDate date) {

        return completedCycles.stream()
                .filter(cycle -> cycle.getActualCycleLength() != null)
                .filter(cycle -> !date.isBefore(cycle.getActualStartDate()))
                .filter(cycle -> date.isBefore(
                        cycle.getActualStartDate().plusDays(cycle.getActualCycleLength())))
                .findFirst();
    }

    // Confirmed: phases from the cycle's actual lengths; period days from the
    // logged start through the logged end, or only the start day without an end
    private CalendarDayDTO completedCycleDay(
            LocalDate date,
            CycleHistory cycle,
            int predictedPeriodLength) {

        int dayIndex = (int) ChronoUnit.DAYS.between(cycle.getActualStartDate(), date);

        String phase = PredictionEngine.calculatePhase(
                dayIndex,
                PredictionEngine.periodLengthForPhase(
                        cycle.getActualPeriodLength(), predictedPeriodLength),
                cycle.getActualCycleLength());

        boolean periodDay = cycle.getActualEndDate() != null
                ? !date.isAfter(cycle.getActualEndDate())
                : dayIndex == 0;

        return new CalendarDayDTO(date, phase, false, periodDay, false, false);
    }

    // Today or earlier in the active cycle: confirmed phase from the actual
    // cycle day, with late days marked.
    //
    // Exception: in GHOST, days from the start of the projected cycle that
    // contains today are shown as projected, so the calendar matches the
    // Dashboard's projected cycle day. They are still marked late.
    private CalendarDayDTO activeCycleDay(
            LocalDate date,
            LocalDate today,
            LocalDate cycleStart,
            Optional<CycleHistory> activeCycle,
            CyclePredictionDTO prediction) {

        boolean lateDay = date.isAfter(prediction.getExpectedStartDate());

        Optional<ProjectedCycleDTO> ghostCycle = currentGhostCycle(prediction);

        if (ghostCycle.isPresent() && !date.isBefore(ghostCycle.get().startDate())) {
            return projectedCycleDay(date, ghostCycle.get(), prediction, lateDay);
        }

        int dayIndex = (int) ChronoUnit.DAYS.between(cycleStart, date);

        String phase = PredictionEngine.calculatePhase(
                dayIndex,
                periodLengthForActivePhase(activeCycle, prediction),
                prediction.getCycleLength());

        ActivePeriod period = activeCyclePeriod(dayIndex, activeCycle, prediction);

        // In EXTENDED, today is also a projected period day, because the
        // next projected period starts today
        if (!period.periodDay && date.equals(today) &&
                isInProjectedPeriod(date, prediction)) {
            period = new ActivePeriod(true, true);
        }

        return new CalendarDayDTO(
                date, phase, false, period.periodDay, period.projected, lateDay);
    }

    // After today: projected, from the projected cycle containing the date, or
    // from the remaining days of the active cycle before the first projection
    private CalendarDayDTO futureDay(
            LocalDate date,
            LocalDate cycleStart,
            Optional<CycleHistory> activeCycle,
            CyclePredictionDTO prediction) {

        if (prediction.isProjectionsHidden()) {
            return CalendarDayDTO.empty(date);
        }

        Optional<ProjectedCycleDTO> projectedCycle = prediction.getProjections()
                .stream()
                .filter(projection -> !date.isBefore(projection.startDate()))
                .max(Comparator.comparing(ProjectedCycleDTO::startDate));

        if (projectedCycle.isPresent()) {

            return projectedCycleDay(date, projectedCycle.get(), prediction, false);
        }

        // Remaining days of the active cycle, before its expected date
        int dayIndex = (int) ChronoUnit.DAYS.between(cycleStart, date);

        String phase = PredictionEngine.calculatePhase(
                dayIndex,
                periodLengthForActivePhase(activeCycle, prediction),
                prediction.getCycleLength());

        ActivePeriod period = activeCyclePeriod(dayIndex, activeCycle, prediction);

        return new CalendarDayDTO(date, phase, true, period.periodDay, period.projected, false);
    }

    // A day inside a projected cycle: projected phase and period days
    private CalendarDayDTO projectedCycleDay(
            LocalDate date,
            ProjectedCycleDTO projection,
            CyclePredictionDTO prediction,
            boolean lateDay) {

        int predictedCycleLength = prediction.getCycleLength();
        int dayIndex = (int) ChronoUnit.DAYS.between(projection.startDate(), date);

        // Nothing beyond the last projected cycle
        if (dayIndex >= predictedCycleLength) {
            return CalendarDayDTO.empty(date);
        }

        String phase = PredictionEngine.calculatePhase(
                dayIndex, prediction.getPeriodLength(), predictedCycleLength);
        boolean periodDay = !date.isAfter(projection.periodEndDate());

        return new CalendarDayDTO(date, phase, true, periodDay, periodDay, lateDay);
    }

    // In GHOST, the first projection is the projected cycle containing today.
    // Empty outside GHOST, and while a "still late" answer hides projections
    private Optional<ProjectedCycleDTO> currentGhostCycle(CyclePredictionDTO prediction) {

        if (prediction.getPredictionState() != PredictionState.GHOST ||
                prediction.getProjections().isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(prediction.getProjections().get(0));
    }

    // Same rule as the prediction's phase, so the calendar and Dashboard agree
    private int periodLengthForActivePhase(
            Optional<CycleHistory> activeCycle,
            CyclePredictionDTO prediction) {

        return PredictionEngine.periodLengthForPhase(
                activeCycle.map(CycleHistory::getActualPeriodLength).orElse(null),
                prediction.getPeriodLength());
    }

    private record ActivePeriod(boolean periodDay, boolean projected) {}

    // Period days of the active cycle: confirmed through the logged end; with
    // no end logged, the start day is confirmed and the following days up to
    // the predicted period length are projected
    private ActivePeriod activeCyclePeriod(
            int dayIndex,
            Optional<CycleHistory> activeCycle,
            CyclePredictionDTO prediction) {

        Optional<LocalDate> loggedEnd = activeCycle.map(CycleHistory::getActualEndDate);

        if (loggedEnd.isPresent()) {
            LocalDate date = prediction.getCycleStartDate().plusDays(dayIndex);
            return new ActivePeriod(!date.isAfter(loggedEnd.get()), false);
        }

        if (dayIndex == 0) {
            return new ActivePeriod(true, false);
        }

        boolean projectedPeriodDay = dayIndex < prediction.getPeriodLength();

        return new ActivePeriod(projectedPeriodDay, projectedPeriodDay);
    }

    private boolean isInProjectedPeriod(LocalDate date, CyclePredictionDTO prediction) {

        return prediction.getProjections()
                .stream()
                .anyMatch(projection ->
                        !date.isBefore(projection.startDate()) &&
                        !date.isAfter(projection.periodEndDate()));
    }
}
