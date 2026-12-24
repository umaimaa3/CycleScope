package backend.prediction.dto;

import java.time.LocalDate;

// A hypothetical future cycle returned with a prediction. Never stored.
// startDate is the projected first day of the period; periodEndDate is
// the projected last day of the period (inclusive).
public record ProjectedCycleDTO(
        LocalDate startDate,
        LocalDate periodEndDate
) {}
