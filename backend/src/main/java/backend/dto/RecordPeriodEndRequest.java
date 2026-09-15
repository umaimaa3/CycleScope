package backend.dto;

import java.time.LocalDate;

public record RecordPeriodEndRequest(
        LocalDate actualEndDate
) {}