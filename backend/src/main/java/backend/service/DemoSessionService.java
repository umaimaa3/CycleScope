package backend.service;

import backend.exception.InvalidRequestException;
import backend.exception.SessionExpiredException;
import backend.model.DemoSession;
import backend.repository.DemoSessionRepository;
import backend.scenario.Scenario;
import backend.scenario.ScenarioRepository;
import backend.workspace.VisitorClock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

// Service layer responsible for creating, resetting, and looking up demo sessions
@Service
public class DemoSessionService {

    private final DemoSessionRepository demoSessionRepository;
    private final ScenarioRepository scenarioRepository;
    private final Clock clock;

    // Scenario dates are relative to the visitor's date
    private final VisitorClock visitorClock;

    public DemoSessionService(
            DemoSessionRepository demoSessionRepository,
            ScenarioRepository scenarioRepository,
            Clock clock,
            VisitorClock visitorClock) {
        this.demoSessionRepository = demoSessionRepository;
        this.scenarioRepository = scenarioRepository;
        this.clock = clock;
        this.visitorClock = visitorClock;
    }

    // Creates a session whose workspace holds a copy of the scenario
    @Transactional
    public DemoSession createSession(Scenario scenario) {

        // randomUUID uses a cryptographically strong generator, so tokens
        // cannot be guessed
        // Flushed so the row exists before the scenario refers to it
        DemoSession session = demoSessionRepository.saveAndFlush(
                new DemoSession(UUID.randomUUID(), clock.instant()));

        scenarioRepository.copyInto(session.getId(), scenario, visitorClock.today());

        return session;
    }

    // Replaces the workspace's data with a fresh copy of the default scenario
    // The session itself is kept, and dates are relative to the day of the reset
    @Transactional
    public void resetWorkspace(Long workspaceId) {
        scenarioRepository.lockWorkspace(workspaceId);
        scenarioRepository.clearWorkspace(workspaceId);
        scenarioRepository.copyInto(workspaceId, Scenario.REGULAR, visitorClock.today());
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
