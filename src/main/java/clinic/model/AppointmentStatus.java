package clinic.model;

/**
 * Lifecycle of an appointment: BOOKED -> CANCELLED (one way only).
 * Cancelled appointments free their slot but stay on record.
 */
public enum AppointmentStatus {
    BOOKED,
    CANCELLED;

    /** True if the appointment still holds its slot. */
    public boolean isActive() {
        return this == BOOKED;
    }
}
