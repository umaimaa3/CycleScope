package backend.service;

import backend.dto.EnergyLogResponse;
import backend.exception.InvalidRequestException;
import backend.exception.NotFoundException;
import backend.repository.EnergyLogRepository;
import backend.workspace.CurrentWorkspace;
import backend.workspace.VisitorClock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

// Service layer responsible for daily energy ratings, one per day
@Service
public class EnergyLogService {

    private static final int MIN_RATING = 1;
    private static final int MAX_RATING = 5;

    private final EnergyLogRepository energyLogRepository;

    // Provides the visitor's date for rejecting future ratings
    private final VisitorClock visitorClock;

    // Identifies the workspace all queries are limited to
    private final CurrentWorkspace currentWorkspace;

    public EnergyLogService(
            EnergyLogRepository energyLogRepository,
            VisitorClock visitorClock,
            CurrentWorkspace currentWorkspace) {
        this.energyLogRepository = energyLogRepository;
        this.visitorClock = visitorClock;
        this.currentWorkspace = currentWorkspace;
    }

    // Retrieves the current workspace's ratings, oldest first
    public List<EnergyLogResponse> getAllRatings() {
        return energyLogRepository.findAllByWorkspaceIdOrderByLogDate(currentWorkspace.getId())
                .stream()
                .map(log -> new EnergyLogResponse(log.getLogDate(), log.getRating()))
                .toList();
    }

    // Saves the rating for a day, replacing an earlier one
    // Throws InvalidRequestException without saving if a value is invalid
    @Transactional
    public EnergyLogResponse saveRating(LocalDate logDate, Integer rating) {

        if (logDate.isAfter(visitorClock.today())) {
            throw new InvalidRequestException("Energy cannot be logged for a future date.");
        }

        if (rating == null || rating < MIN_RATING || rating > MAX_RATING) {
            throw new InvalidRequestException("rating must be between "
                    + MIN_RATING + " and " + MAX_RATING + ".");
        }

        energyLogRepository.saveRating(currentWorkspace.getId(), logDate, rating);

        return new EnergyLogResponse(logDate, rating);
    }

    // Deletes the rating for a day
    // Throws NotFoundException if the current workspace has none for it
    @Transactional
    public void deleteRating(LocalDate logDate) {

        int deleted = energyLogRepository.deleteByWorkspaceIdAndLogDate(
                currentWorkspace.getId(), logDate);

        if (deleted == 0) {
            throw new NotFoundException("No energy is logged for " + logDate + ".");
        }
    }
}
