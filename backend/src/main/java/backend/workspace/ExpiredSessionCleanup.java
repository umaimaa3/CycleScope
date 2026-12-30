package backend.workspace;

import backend.service.DemoSessionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Regularly deletes expired demo sessions and their data
//
// Runs soon after start-up too, so it still happens on a host that restarts often
@Component
public class ExpiredSessionCleanup {

    private static final Logger logger = LoggerFactory.getLogger(ExpiredSessionCleanup.class);

    private final DemoSessionService demoSessionService;

    public ExpiredSessionCleanup(DemoSessionService demoSessionService) {
        this.demoSessionService = demoSessionService;
    }

    @Scheduled(
            initialDelayString = "${cyclescope.session.cleanup-initial-delay}",
            fixedDelayString = "${cyclescope.session.cleanup-interval}")
    public void deleteExpiredSessions() {

        int deleted = demoSessionService.deleteExpiredSessions();

        // Only the count: tokens and visitor data are never logged
        if (deleted > 0) {
            logger.info("Deleted {} expired demo sessions.", deleted);
        }
    }
}
