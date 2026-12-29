package backend.workspace;

import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;

// Holds the workspace of the current request, one instance per request
// WorkspaceInterceptor sets it before the controller runs
@Component
@RequestScope
public class CurrentWorkspace {

    private Long id;

    public void setId(Long id) {
        this.id = id;
    }

    // Fails instead of returning null, so a query can never run unscoped
    public Long getId() {

        if (id == null) {
            throw new IllegalStateException("No workspace has been set for this request.");
        }

        return id;
    }
}
