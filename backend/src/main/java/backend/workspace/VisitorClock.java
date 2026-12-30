package backend.workspace;

import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

// Provides "today" in the visitor's time zone, one instance per request
// Services use this instead of LocalDate.now(), so a visitor never sees the
// server's date. UTC is used when the time zone is missing or unknown
@Component
@RequestScope
public class VisitorClock {

    private final Clock clock;

    private ZoneId zone = ZoneOffset.UTC;

    public VisitorClock(Clock clock) {
        this.clock = clock;
    }

    // timeZone is an IANA name such as "America/Toronto"
    // An unknown name is not an error, because a browser may know a newer
    // time zone than the server does
    public void setTimeZone(String timeZone) {

        if (timeZone == null) {
            return;
        }

        try {
            zone = ZoneId.of(timeZone);
        } catch (DateTimeException exception) {
            zone = ZoneOffset.UTC;
        }
    }

    public LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), zone);
    }
}
