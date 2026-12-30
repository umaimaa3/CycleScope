package backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {

    // Provides the current time. Services that need "today" use VisitorClock,
    // which applies the visitor's time zone
    // Injecting a Clock instead of calling LocalDate.now() directly
    // lets tests supply a fixed date
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
