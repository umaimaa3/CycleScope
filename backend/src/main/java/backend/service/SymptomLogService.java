package backend.service;

import backend.dto.SymptomLogRequest;
import backend.exception.InvalidRequestException;
import backend.exception.NotFoundException;
import backend.model.SymptomLog;
import backend.repository.SymptomLogRepository;
import backend.workspace.CurrentWorkspace;
import backend.workspace.VisitorClock;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

// Service layer responsible for managing symptom records
@Service
public class SymptomLogService {

    // Matches the length of the symptom database column
    private static final int MAX_SYMPTOM_LENGTH = 255;

    private static final int MIN_INTENSITY = 1;
    private static final int MAX_INTENSITY = 5;

    // Repository used to access SymptomLog records in the database
    private final SymptomLogRepository symptomLogRepository;

    // Provides the visitor's date for rejecting future symptom logs
    private final VisitorClock visitorClock;

    // Identifies the workspace all queries are limited to
    private final CurrentWorkspace currentWorkspace;

    // Constructor injection provides the repository, clock, and workspace dependencies
    public SymptomLogService(
            SymptomLogRepository symptomLogRepository,
            VisitorClock visitorClock,
            CurrentWorkspace currentWorkspace) {
        this.symptomLogRepository = symptomLogRepository;
        this.visitorClock = visitorClock;
        this.currentWorkspace = currentWorkspace;
    }

    // Retrieves all symptoms recorded in the current workspace
    public List<SymptomLog> getAllSymptoms() {
        return symptomLogRepository.findAllByWorkspaceId(currentWorkspace.getId());
    }

    // Rejects symptom logs with a missing or future date, a missing or
    // overly long symptom name, or an intensity outside the 1–5 scale
    private void validateSymptomLog(SymptomLogRequest request) {

        if (request.logDate() == null) {
            throw new InvalidRequestException("logDate is required.");
        }

        if (request.logDate().isAfter(visitorClock.today())) {
            throw new InvalidRequestException("logDate cannot be in the future.");
        }

        if (request.symptom() == null || request.symptom().isBlank()) {
            throw new InvalidRequestException("symptom is required.");
        }

        if (request.symptom().length() > MAX_SYMPTOM_LENGTH) {
            throw new InvalidRequestException(
                    "symptom must be at most " + MAX_SYMPTOM_LENGTH + " characters.");
        }

        Integer intensity = request.intensity();

        if (intensity != null && (intensity < MIN_INTENSITY || intensity > MAX_INTENSITY)) {
            throw new InvalidRequestException("intensity must be between "
                    + MIN_INTENSITY + " and " + MAX_INTENSITY + ".");
        }
    }

    // Saves a new symptom record to the database
    // Throws InvalidRequestException without saving if any value is invalid
    public SymptomLog addSymptom(SymptomLogRequest request) {

        validateSymptomLog(request);

        SymptomLog symptomLog = new SymptomLog(
                request.logDate(), request.symptom(), request.intensity());
        symptomLog.setWorkspaceId(currentWorkspace.getId());

        return symptomLogRepository.save(symptomLog);
    }

    // Deletes a symptom record by its database ID
    // Throws NotFoundException if no symptom in the current workspace has this ID
    public void deleteSymptom(Long id) {

        SymptomLog symptomLog = symptomLogRepository
                .findByIdAndWorkspaceId(id, currentWorkspace.getId())
                .orElseThrow(() -> new NotFoundException("Symptom log " + id + " was not found."));

        symptomLogRepository.delete(symptomLog);
    }
}
