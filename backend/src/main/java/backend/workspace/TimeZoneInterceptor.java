package backend.workspace;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

// Reads the visitor's time zone header before controllers run
public class TimeZoneInterceptor implements HandlerInterceptor {

    public static final String TIME_ZONE_HEADER = "X-Time-Zone";

    private final VisitorClock visitorClock;

    public TimeZoneInterceptor(VisitorClock visitorClock) {
        this.visitorClock = visitorClock;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler) {

        visitorClock.setTimeZone(request.getHeader(TIME_ZONE_HEADER));

        return true;
    }
}
