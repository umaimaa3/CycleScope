package backend.dto;

import java.util.UUID;

// token is the value to send in the X-Demo-Session header
public record DemoSessionResponse(UUID token) {
}
