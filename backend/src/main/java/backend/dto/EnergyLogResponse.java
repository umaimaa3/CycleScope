package backend.dto;

import java.time.LocalDate;

public record EnergyLogResponse(LocalDate logDate, int rating) {
}
