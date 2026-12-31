package backend.controller;

import backend.dto.EnergyLogRequest;
import backend.dto.EnergyLogResponse;
import backend.service.EnergyLogService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

// A day has at most one rating, so the date identifies it
@RestController
@RequestMapping("/api/energy-logs")
public class EnergyLogController {

    private final EnergyLogService energyLogService;

    public EnergyLogController(EnergyLogService energyLogService) {
        this.energyLogService = energyLogService;
    }

    // GET /api/energy-logs
    // Returns all energy ratings, oldest first
    @GetMapping
    public List<EnergyLogResponse> getAllRatings() {
        return energyLogService.getAllRatings();
    }

    // PUT /api/energy-logs/{date}
    // Saves the day's rating, replacing an earlier one
    // Returns 400 Bad Request if the date is in the future or the rating is
    // not from 1 to 5
    @PutMapping("/{date}")
    public EnergyLogResponse saveRating(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestBody EnergyLogRequest request) {
        return energyLogService.saveRating(date, request.rating());
    }

    // DELETE /api/energy-logs/{date}
    // Returns 404 Not Found if the day has no rating
    @DeleteMapping("/{date}")
    public void deleteRating(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        energyLogService.deleteRating(date);
    }
}
