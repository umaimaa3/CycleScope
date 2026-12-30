package backend.controller;

import backend.dto.DemoSessionResponse;
import backend.scenario.Scenario;
import backend.service.DemoSessionService;
import backend.workspace.CurrentWorkspace;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController

// Creating a session is the only request that does not need an existing one
@RequestMapping("/api/demo-sessions")
public class DemoSessionController {

    private final DemoSessionService demoSessionService;
    private final CurrentWorkspace currentWorkspace;

    public DemoSessionController(
            DemoSessionService demoSessionService,
            CurrentWorkspace currentWorkspace) {
        this.demoSessionService = demoSessionService;
        this.currentWorkspace = currentWorkspace;
    }

    // POST /api/demo-sessions
    // Creates a demo session with fictional starting data and returns its token
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DemoSessionResponse createSession() {
        return new DemoSessionResponse(
                demoSessionService.createSession(Scenario.REGULAR).getToken());
    }

    // POST /api/demo-sessions/reset
    // Restores the current session's fictional starting data
    @PostMapping("/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetSession() {
        demoSessionService.resetWorkspace(currentWorkspace.getId());
    }
}
