package backend.controller;

import backend.model.CycleHistory;
import backend.dto.RecordPeriodStartRequest;
import backend.dto.RecordPeriodEndRequest;
import backend.service.CycleHistoryService;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;

import java.util.List;

@RestController

// All endpoints begin with /api/cycle-history
@RequestMapping("/api/cycle-history")
public class CycleHistoryController {

    // Service responsible for cycle-history business logic
    private final CycleHistoryService cycleHistoryService;

    // Spring injects CycleHistoryService through the constructor
    public CycleHistoryController(CycleHistoryService cycleHistoryService) {
        this.cycleHistoryService = cycleHistoryService;
    }

    // GET /api/cycle-history
    // Returns all stored cycle-history records
    @GetMapping
    public List<CycleHistory> getAllCycles() {
        return cycleHistoryService.getAllCycles();
    }

    // GET /api/cycle-history/{id}
    // Retrieves a specific cycle by its database ID
    // Returns 404 Not Found if no cycle has this ID
    @GetMapping("/{id}")
    public ResponseEntity<CycleHistory> getCycleById(@PathVariable Long id) {
        return ResponseEntity.of(cycleHistoryService.getCycleById(id));
    }

    // GET /api/cycle-history/latest
    // Returns the cycle with the highest cycle number
    // Returns 404 Not Found if no cycles have been recorded
    @GetMapping("/latest")
    public ResponseEntity<CycleHistory> getLatestCycle() {
        return ResponseEntity.of(cycleHistoryService.getLatestCycle());
    }

    // GET /api/cycle-history/current
    // Returns the current active cycle
    // Returns 404 Not Found if there is no active cycle
    @GetMapping("/current")
    public ResponseEntity<CycleHistory> getCurrentCycle() {
        return ResponseEntity.of(cycleHistoryService.getCurrentCycle());
    }

    // POST /api/cycle-history/start
    // Records a new period start and creates a new active cycle
    // Returns 400 Bad Request if the start date is missing, in the future,
    // or not after the latest recorded cycle's start
    // The optional "uncertain" flag marks the new cycle's start date as uncertain
    @PostMapping("/start")
    public CycleHistory recordPeriodStart(
            @RequestBody RecordPeriodStartRequest request) {

        return cycleHistoryService.recordPeriodStart(
                request.actualStartDate(),
                request.isUncertain());
    }

    // POST /api/cycle-history/{id}/end
    // Records the actual period end date
    // Returns 404 Not Found if the cycle does not exist, 409 Conflict if it
    // is not the active cycle, and 400 Bad Request if the end date is
    // missing, before the cycle's start, or in the future
    @PostMapping("/{id}/end")
    public CycleHistory recordPeriodEnd(
            @PathVariable Long id,
            @RequestBody RecordPeriodEndRequest request) {

        return cycleHistoryService.recordPeriodEnd(id, request.actualEndDate());
    }

    // DELETE /api/cycle-history/{id}
    // Undoes the latest period start: deletes the active cycle and reopens
    // the previous cycle
    // Returns 404 Not Found if the cycle does not exist, and 409 Conflict if
    // it is not the active cycle
    @DeleteMapping("/{id}")
    public void undoLatestPeriodStart(@PathVariable Long id) {

        cycleHistoryService.undoLatestPeriodStart(id);
    }

    // DELETE /api/cycle-history/{id}/end
    // Clears the active cycle's period end
    // Returns 404 Not Found if the cycle does not exist, and 409 Conflict if
    // it is not the active cycle
    @DeleteMapping("/{id}/end")
    public CycleHistory clearPeriodEnd(@PathVariable Long id) {

        return cycleHistoryService.clearPeriodEnd(id);
    }

    // POST /api/cycle-history/{id}/still-late
    // Records the visitor's "still late" answer to the Ghost prompt
    // Returns 404 Not Found if the cycle does not exist, and 409 Conflict if
    // it is not the active cycle or is not in the GHOST state
    @PostMapping("/{id}/still-late")
    public CycleHistory recordStillLate(@PathVariable Long id) {

        return cycleHistoryService.recordStillLate(id);
    }
    
}

