package backend.service;

import backend.exception.InvalidRequestException;
import backend.exception.NotFoundException;
import backend.model.SymptomLog;
import backend.repository.SymptomLogRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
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

    // Provides today's date for rejecting future symptom logs
    private final Clock clock;

    // Constructor injection provides the repository and clock dependencies
    public SymptomLogService(SymptomLogRepository symptomLogRepository, Clock clock) {
        this.symptomLogRepository = symptomLogRepository;
        this.clock = clock;
    }

    // Retrieves all recorded symptoms
    public List<SymptomLog> getAllSymptoms() {
        return symptomLogRepository.findAll();
    }

    // Rejects symptom logs with a missing or future date, a missing or
    // overly long symptom name, or an intensity outside the 1–5 scale
    private void validateSymptomLog(SymptomLog symptomLog) {

        if (symptomLog.getLogDate() == null) {
            throw new InvalidRequestException("logDate is required.");
        }

        if (symptomLog.getLogDate().isAfter(LocalDate.now(clock))) {
            throw new InvalidRequestException("logDate cannot be in the future.");
        }

        if (symptomLog.getSymptom() == null || symptomLog.getSymptom().isBlank()) {
            throw new InvalidRequestException("symptom is required.");
        }

        if (symptomLog.getSymptom().length() > MAX_SYMPTOM_LENGTH) {
            throw new InvalidRequestException(
                    "symptom must be at most " + MAX_SYMPTOM_LENGTH + " characters.");
        }

        Integer intensity = symptomLog.getIntensity();

        if (intensity != null && (intensity < MIN_INTENSITY || intensity > MAX_INTENSITY)) {
            throw new InvalidRequestException("intensity must be between "
                    + MIN_INTENSITY + " and " + MAX_INTENSITY + ".");
        }
    }

    // Saves a new symptom record to the database
    // Throws InvalidRequestException without saving if any value is invalid
    public SymptomLog addSymptom(SymptomLog symptomLog) {

        validateSymptomLog(symptomLog);

        return symptomLogRepository.save(symptomLog);
    }

    // Deletes a symptom record by its database ID
    // Throws NotFoundException if no symptom record has this ID
    public void deleteSymptom(Long id) {

        if (!symptomLogRepository.existsById(id)) {
            throw new NotFoundException("Symptom log " + id + " was not found.");
        }

        symptomLogRepository.deleteById(id);
    }
}
