package backend.model;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.time.Instant;
import java.util.UUID;

// A visitor's demo session, which owns exactly one workspace
@Entity
public class DemoSession {

    // Internal ID that workspaceId columns refer to
    // It is never sent to the browser
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Random identifier the browser sends with each request
    private UUID token;

    private Instant createdAt;

    // Used to expire inactive sessions
    private Instant lastActiveAt;

    protected DemoSession() {}

    public DemoSession(UUID token, Instant createdAt) {
        this.token = token;
        this.createdAt = createdAt;
        this.lastActiveAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public UUID getToken() {
        return token;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastActiveAt() {
        return lastActiveAt;
    }
}
