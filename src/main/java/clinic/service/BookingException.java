package clinic.service;

/** A booking request that breaks a clinic rule (slot taken, clinic closed, date in the past...). */
public class BookingException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public BookingException(String message) {
        super(message);
    }
}
