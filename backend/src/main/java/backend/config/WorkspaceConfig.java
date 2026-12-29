package backend.config;

import backend.service.DemoSessionService;
import backend.workspace.CurrentWorkspace;
import backend.workspace.WorkspaceInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

// Requires a demo session for every API endpoint except the one that creates it
@Configuration
public class WorkspaceConfig implements WebMvcConfigurer {

    private final DemoSessionService demoSessionService;
    private final CurrentWorkspace currentWorkspace;

    public WorkspaceConfig(
            DemoSessionService demoSessionService,
            CurrentWorkspace currentWorkspace) {
        this.demoSessionService = demoSessionService;
        this.currentWorkspace = currentWorkspace;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new WorkspaceInterceptor(demoSessionService, currentWorkspace))
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/demo-sessions");
    }
}
