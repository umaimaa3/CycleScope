package backend.dto;

import java.time.LocalDate;

// uncertain is optional: true when the visitor is not sure about the start date
public record RecordPeriodStartRequest(
        LocalDate actualStartDate,
        Boolean uncertain
) {

    public boolean isUncertain() {
        return Boolean.TRUE.equals(uncertain);
    }
}
