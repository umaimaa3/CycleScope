package backend.controller;

import backend.dto.DemoSessionResponse;
import backend.service.DemoSessionService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController

// The only endpoint that does not need an existing demo session
@RequestMapping("/api/demo-sessions")
public class DemoSessionController {

    private final DemoSessionService demoSessionService;

    public DemoSessionController(DemoSessionService demoSessionService) {
        this.demoSessionService = demoSessionService;
    }

    // POST /api/demo-sessions
    // Creates a demo session with an empty workspace and returns its token
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DemoSessionResponse createSession() {
        return new DemoSessionResponse(demoSessionService.createSession().getToken());
    }
}
