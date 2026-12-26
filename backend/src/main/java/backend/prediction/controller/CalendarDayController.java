package backend.prediction.controller;

import backend.prediction.dto.CalendarDayDTO;
import backend.prediction.service.CalendarDayService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/calendar-days")
public class CalendarDayController {

    private final CalendarDayService calendarDayService;

    public CalendarDayController(CalendarDayService calendarDayService) {
        this.calendarDayService = calendarDayService;
    }

    // GET /api/calendar-days?from=YYYY-MM-DD&to=YYYY-MM-DD
    // Returns per-day cycle information for each date from "from" to "to", inclusive
    // Returns 400 Bad Request if a date is missing or invalid, "from" is after
    // "to", or the range covers more than 42 days
    @GetMapping
    public List<CalendarDayDTO> getCalendarDays(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        return calendarDayService.getCalendarDays(from, to);
    }
}
