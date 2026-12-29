package backend.dto;

import java.time.LocalDate;

// Has no id, so creating a symptom cannot overwrite an existing record
public record SymptomLogRequest(
        LocalDate logDate,
        String symptom,
        Integer intensity
) {
}
