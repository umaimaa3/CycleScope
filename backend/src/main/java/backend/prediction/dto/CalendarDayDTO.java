package backend.prediction.dto;

import java.time.LocalDate;

// Cycle information for one calendar date (PROJECT_SPEC.md Section 4, "Calendar").
//
// phase is null when nothing is known about the date. phaseProjected and
// periodProjected say whether that information is an estimate rather than
// confirmed. lateDay marks days of the active cycle after its expected date.
public record CalendarDayDTO(
        LocalDate date,
        String phase,
        boolean phaseProjected,
        boolean periodDay,
        boolean periodProjected,
        boolean lateDay
) {

    // A date with no cycle information
    public static CalendarDayDTO empty(LocalDate date) {
        return new CalendarDayDTO(date, null, false, false, false, false);
    }
}
