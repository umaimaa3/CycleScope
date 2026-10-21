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
    @GetMapping("/{id}")
    public CycleHistory getCycleById(@PathVariable Long id) {
        return cycleHistoryService.getCycleById(id)
        .orElse(null);
    }

    // GET /api/cycle-history/latest
    // Returns the cycle with the highest cycle number
    @GetMapping("/latest")
    public CycleHistory getLatestCycle() {
        return cycleHistoryService.getLatestCycle()
                .orElse(null);
    }

    // GET /api/cycle-history/current
    // Returns the current active cycle
    @GetMapping("/current")
    public CycleHistory getCurrentCycle() {
        return cycleHistoryService.getCurrentCycle()
                .orElse(null);
    }

    // POST /api/cycle-history/start
    // Records a new period start and creates a new active cycle
    // Returns 400 Bad Request if the start date is missing or not after
    // the latest recorded cycle's start
    @PostMapping("/start")
    public ResponseEntity<CycleHistory> recordPeriodStart(
            @RequestBody RecordPeriodStartRequest request) {

        return cycleHistoryService
                .recordPeriodStart(request.actualStartDate())
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.badRequest().build());
    }

    // POST /api/cycle-history/{id}/end
    // Records the actual period end date
    @PostMapping("/{id}/end")
    public ResponseEntity<CycleHistory> recordPeriodEnd(
            @PathVariable Long id,
            @RequestBody RecordPeriodEndRequest request) {

        return cycleHistoryService
                .recordPeriodEnd(id, request.actualEndDate())
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
    
}

