package backend.exception;

// Thrown when a request conflicts with a record's current state,
// such as recording a period end on a completed cycle
// Returned to the client as HTTP 409 Conflict
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
