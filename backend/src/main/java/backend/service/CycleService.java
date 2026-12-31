package backend.service;

import backend.exception.InvalidRequestException;
import backend.model.CycleData;
import backend.prediction.engine.PredictionEngine;
import backend.repository.CycleRepository;
import java.time.LocalDate;
import backend.workspace.CurrentWorkspace;
import backend.workspace.VisitorClock;
import org.springframework.stereotype.Service;

// Service layer responsible for managing the user's cycle configuration
@Service
public class CycleService {

    // Supported ranges for the configured fallback lengths, in days
    private static final int MIN_CYCLE_LENGTH = 15;
    private static final int MAX_CYCLE_LENGTH = 60;
    private static final int MIN_PERIOD_LENGTH = 1;
    private static final int MAX_PERIOD_LENGTH = PredictionEngine.MAXIMUM_PERIOD_LENGTH;

    // Repository used to access CycleData records in the database
    private final CycleRepository cycleRepository;

    // Provides the visitor's date for the default last period start
    private final VisitorClock visitorClock;

    // Identifies the workspace all queries are limited to
    private final CurrentWorkspace currentWorkspace;

    // Constructor injection provides the repository, clock, and workspace dependencies
    public CycleService(
            CycleRepository cycleRepository,
            VisitorClock visitorClock,
            CurrentWorkspace currentWorkspace) {
        this.cycleRepository = cycleRepository;
        this.visitorClock = visitorClock;
        this.currentWorkspace = currentWorkspace;
    }

    // Retrieves the current workspace's stored cycle configuration
    // If none exists, returns default values for initial use
    public CycleData getCycleData() {
        return cycleRepository.findByWorkspaceId(currentWorkspace.getId())
                .orElse(new CycleData(28, 5, visitorClock.today()));
    }

    // Rejects cycle configurations outside the supported ranges
    private void validateCycleData(CycleData cycleData) {

        int cycleLength = cycleData.getCycleLength();
        int periodLength = cycleData.getPeriodLength();

        if (cycleLength < MIN_CYCLE_LENGTH || cycleLength > MAX_CYCLE_LENGTH) {
            throw new InvalidRequestException("cycleLength must be between "
                    + MIN_CYCLE_LENGTH + " and " + MAX_CYCLE_LENGTH + " days.");
        }

        if (periodLength < MIN_PERIOD_LENGTH || periodLength > MAX_PERIOD_LENGTH) {
            throw new InvalidRequestException("periodLength must be between "
                    + MIN_PERIOD_LENGTH + " and " + MAX_PERIOD_LENGTH + " days.");
        }

        if (periodLength >= cycleLength) {
            throw new InvalidRequestException("periodLength must be shorter than cycleLength.");
        }

        if (cycleData.getLastPeriod() == null) {
            throw new InvalidRequestException("lastPeriod is required.");
        }

        if (cycleData.getLastPeriod().isAfter(visitorClock.today())) {
            throw new InvalidRequestException("lastPeriod cannot be in the future.");
        }
    }

    // Validates and saves the user's cycle configuration
    // Throws InvalidRequestException without saving if any value is invalid
    public CycleData saveCycleData(CycleData cycleData) {

        validateCycleData(cycleData);

        // Retrieve the existing configuration if one exists
        // Otherwise, create a new CycleData object
        CycleData existingCycleData = cycleRepository
                .findByWorkspaceId(currentWorkspace.getId())
                .orElseGet(() -> {
                    CycleData newCycleData = new CycleData();
                    newCycleData.setWorkspaceId(currentWorkspace.getId());
                    return newCycleData;
                });

        // Update the stored configuration with the new values
        existingCycleData.setCycleLength(cycleData.getCycleLength());
        existingCycleData.setPeriodLength(cycleData.getPeriodLength());
        existingCycleData.setLastPeriod(cycleData.getLastPeriod());

        // Save the configuration to the database
        return cycleRepository.save(existingCycleData); 
    }
}
