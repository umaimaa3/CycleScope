package backend.workspace;

import backend.service.DemoSessionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.servlet.HandlerInterceptor;

// Resolves the demo session header to a workspace before controllers run
// Requests without a valid session are rejected here
public class WorkspaceInterceptor implements HandlerInterceptor {

    public static final String SESSION_HEADER = "X-Demo-Session";

    private final DemoSessionService demoSessionService;
    private final CurrentWorkspace currentWorkspace;

    public WorkspaceInterceptor(
            DemoSessionService demoSessionService,
            CurrentWorkspace currentWorkspace) {
        this.demoSessionService = demoSessionService;
        this.currentWorkspace = currentWorkspace;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler) {

        // Browsers never send custom headers with a CORS preflight request
        if (CorsUtils.isPreFlightRequest(request)) {
            return true;
        }

        currentWorkspace.setId(
                demoSessionService.resolveWorkspaceId(request.getHeader(SESSION_HEADER)));

        return true;
    }
}
