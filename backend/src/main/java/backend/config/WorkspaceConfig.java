package backend.config;

import backend.service.DemoSessionService;
import backend.workspace.CurrentWorkspace;
import backend.workspace.TimeZoneInterceptor;
import backend.workspace.VisitorClock;
import backend.workspace.WorkspaceInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.WebContentInterceptor;

// Reads the visitor's time zone for every API request, and requires a demo
// session for every endpoint except the one that creates it
@Configuration
public class WorkspaceConfig implements WebMvcConfigurer {

    private final DemoSessionService demoSessionService;
    private final CurrentWorkspace currentWorkspace;
    private final VisitorClock visitorClock;

    public WorkspaceConfig(
            DemoSessionService demoSessionService,
            CurrentWorkspace currentWorkspace,
            VisitorClock visitorClock) {
        this.demoSessionService = demoSessionService;
        this.currentWorkspace = currentWorkspace;
        this.visitorClock = visitorClock;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {

        // The same URL returns different data for each session, so browsers must
        // not store responses. Without this, Chrome keeps a 410 and returns it
        // again for the new session
        WebContentInterceptor noStore = new WebContentInterceptor();
        noStore.setCacheControl(CacheControl.noStore());
        registry.addInterceptor(noStore).addPathPatterns("/api/**");

        registry.addInterceptor(new TimeZoneInterceptor(visitorClock))
                .addPathPatterns("/api/**");

        registry.addInterceptor(new WorkspaceInterceptor(demoSessionService, currentWorkspace))
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/demo-sessions");
    }
}
