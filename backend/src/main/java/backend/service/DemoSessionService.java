package backend.service;

import backend.exception.InvalidRequestException;
import backend.exception.SessionExpiredException;
import backend.model.DemoSession;
import backend.repository.DemoSessionRepository;
import backend.scenario.Scenario;
import backend.scenario.ScenarioRepository;
import backend.workspace.VisitorClock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

// Service layer responsible for creating, resetting, looking up, and
// expiring demo sessions
@Service
public class DemoSessionService {

    // Activity is recorded at most this often, so that most requests do not
    // write to the database
    private static final Duration ACTIVITY_INTERVAL = Duration.ofMinutes(5);

    private final DemoSessionRepository demoSessionRepository;
    private final ScenarioRepository scenarioRepository;
    private final Clock clock;

    // Scenario dates are relative to the visitor's date
    private final VisitorClock visitorClock;

    // How long a session can be inactive before it expires
    private final Duration timeout;

    public DemoSessionService(
            DemoSessionRepository demoSessionRepository,
            ScenarioRepository scenarioRepository,
            Clock clock,
            VisitorClock visitorClock,
            @Value("${cyclescope.session.timeout}") Duration timeout) {
        this.demoSessionRepository = demoSessionRepository;
        this.scenarioRepository = scenarioRepository;
        this.clock = clock;
        this.visitorClock = visitorClock;
        this.timeout = timeout;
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

    // Deletes expired sessions with all their data and returns how many there were
    @Transactional
    public int deleteExpiredSessions() {
        return demoSessionRepository.deleteInactiveSince(expiryCutoff());
    }

    // Sessions last used at or before this moment have expired
    private Instant expiryCutoff() {
        return clock.instant().minus(timeout);
    }

    // Returns the workspace ID of the session with this token and records
    // that the session is in use
    // Throws InvalidRequestException if the token is missing or malformed,
    // and SessionExpiredException if no session has it or it has expired
    @Transactional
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

        Instant cutoff = expiryCutoff();

        DemoSession session = demoSessionRepository.findByToken(parsedToken)
                .filter(found -> found.getLastActiveAt().isAfter(cutoff))
                .orElseThrow(() -> new SessionExpiredException(
                        "This demo session has expired. Please start a new one."));

        Instant now = clock.instant();

        if (!session.getLastActiveAt().plus(ACTIVITY_INTERVAL).isAfter(now)) {
            demoSessionRepository.recordActivity(session.getId(), now);
        }

        return session.getId();
    }
}
