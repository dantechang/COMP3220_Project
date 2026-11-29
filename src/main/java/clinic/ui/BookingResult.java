package clinic.ui;

public record BookingResult(boolean success, String message) {
    public static BookingResult error(String message) {
        return new BookingResult(false, message);
    }
}
