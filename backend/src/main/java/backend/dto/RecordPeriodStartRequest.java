package backend.dto;

import java.time.LocalDate;

public record RecordPeriodStartRequest(
        LocalDate actualStartDate
) {}
