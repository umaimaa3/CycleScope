package backend.exception;

// Thrown when request data breaks a validation or business rule
// Returned to the client as HTTP 400 Bad Request
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
