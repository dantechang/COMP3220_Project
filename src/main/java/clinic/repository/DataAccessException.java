package clinic.repository;

/**
 * Storage failure (file missing, disk full, SQL error). Wraps SQLException so
 * services and the UI do not depend on JDBC classes.
 */
public class DataAccessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
