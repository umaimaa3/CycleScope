package backend.exception;

// Thrown when a requested record does not exist
// Returned to the client as HTTP 404 Not Found
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
