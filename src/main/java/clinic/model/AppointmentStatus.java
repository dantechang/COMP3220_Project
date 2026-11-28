package clinic.model;

/** Lifecycle of an appointment. Cancelled appointments free their slot. */
public enum AppointmentStatus {
    BOOKED,
    CANCELLED
}
