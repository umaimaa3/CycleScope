package backend.service;

import backend.exception.InvalidRequestException;
import backend.exception.SessionExpiredException;
import backend.model.DemoSession;
import backend.repository.DemoSessionRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.UUID;

// Service layer responsible for creating and looking up demo sessions
@Service
public class DemoSessionService {

    private final DemoSessionRepository demoSessionRepository;
    private final Clock clock;

    public DemoSessionService(DemoSessionRepository demoSessionRepository, Clock clock) {
        this.demoSessionRepository = demoSessionRepository;
        this.clock = clock;
    }

    // Creates a session with an empty workspace
    public DemoSession createSession() {

        // randomUUID uses a cryptographically strong generator, so tokens
        // cannot be guessed
        return demoSessionRepository.save(
                new DemoSession(UUID.randomUUID(), clock.instant()));
    }

    // Returns the workspace ID of the session with this token
    // Throws InvalidRequestException if the token is missing or malformed,
    // and SessionExpiredException if no session has it
    public Long resolveWorkspaceId(String token) {

        if (token == null || token.isBlank()) {
            throw new InvalidRequestException("A demo session is required.");
        }

        UUID parsedToken;

        try {
            parsedToken = UUID.fromString(token);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException("The demo session identifier is not valid.");
        }

        return demoSessionRepository.findByToken(parsedToken)
                .map(DemoSession::getId)
                .orElseThrow(() -> new SessionExpiredException(
                        "This demo session has expired. Please start a new one."));
    }
}
