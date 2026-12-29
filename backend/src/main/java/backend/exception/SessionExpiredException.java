package backend.exception;

// Thrown when a request's demo session does not exist, usually because it
// has expired. Returned to the client as HTTP 410 Gone, so the frontend can
// tell it apart from a missing record (404)
public class SessionExpiredException extends RuntimeException {

    public SessionExpiredException(String message) {
        super(message);
    }
}
