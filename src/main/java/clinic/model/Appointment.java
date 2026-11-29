package clinic.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * A booking of one patient with one doctor at a date and time.
 *
 * D2 changes: fields are final, the constructor rejects missing data,
 * contact formatting is delegated to Patient.getContactInfo(), and the
 * appointment now has a status so it can be cancelled.
 * D3: immutable. cancel() returns a cancelled copy instead of changing this object,
 * so code that only reads appointments (e.g. the UI list) cannot cancel one, and the
 * appointment itself enforces when it may be cancelled (Information Expert).
 */
public class Appointment {

    private final int appointmentId;
    private final Patient patient;
    private final Doctor doctor;
    private final LocalDate date;
    private final LocalTime time;
    private final AppointmentStatus status;

    /** A new appointment; it starts as BOOKED. */
    public Appointment(int appointmentId, Patient patient, Doctor doctor,
                       LocalDate date, LocalTime time) {
        this(appointmentId, patient, doctor, date, time, AppointmentStatus.BOOKED);
    }

    /** D3: rebuilds an appointment loaded from storage, keeping its saved status. */
    public Appointment(int appointmentId, Patient patient, Doctor doctor,
                       LocalDate date, LocalTime time, AppointmentStatus status) {
        if (appointmentId <= 0) {
            throw new IllegalArgumentException("Appointment ID must be positive");
        }
        if (patient == null || doctor == null) {
            throw new IllegalArgumentException("An appointment needs a patient and a doctor");
        }
        if (date == null || time == null) {
            throw new IllegalArgumentException("An appointment needs a date and a time");
        }
        if (status == null) {
            throw new IllegalArgumentException("An appointment needs a status");
        }
        this.appointmentId = appointmentId;
        this.patient = patient;
        this.doctor = doctor;
        this.date = date;
        this.time = time;
        this.status = status;
    }

    public int getAppointmentId() {
        return appointmentId;
    }

    public Patient getPatient() {
        return patient;
    }

    public Doctor getDoctor() {
        return doctor;
    }

    public LocalDate getDate() {
        return date;
    }

    public LocalTime getTime() {
        return time;
    }

    public LocalDateTime getStart() {
        return LocalDateTime.of(date, time);
    }

    public AppointmentStatus getStatus() {
        return status;
    }

    public boolean isActive() {
        return status.isActive();
    }

    /**
     * Returns a cancelled copy of this appointment, which frees its slot.
     * Only a booked appointment that has not started yet can be cancelled.
     *
     * @param now the current time (from the service's Clock)
     * @throws IllegalStateException if it is already cancelled or has already started
     */
    public Appointment cancel(LocalDateTime now) {
        if (!isActive()) {
            throw new IllegalStateException("Appointment " + appointmentId + " is already cancelled");
        }
        if (!getStart().isAfter(now)) {
            throw new IllegalStateException("Appointment " + appointmentId
                    + " has already started or taken place, so it cannot be cancelled");
        }
        return new Appointment(appointmentId, patient, doctor, date, time, AppointmentStatus.CANCELLED);
    }

    /** True if this active appointment uses the same doctor at the same date and time. */
    public boolean occupiesSlot(Doctor otherDoctor, LocalDate otherDate, LocalTime otherTime) {
        return isActive()
                && doctor.getDoctorId() == otherDoctor.getDoctorId()
                && date.equals(otherDate)
                && time.equals(otherTime);
    }

    @Override
    public String toString() {
        return "Appointment ID: " + appointmentId + (isActive() ? "" : " [CANCELLED]") +
               "\nPatient: " + patient +
               "\nContact: " + patient.getContactInfo() +
               "\nDoctor: " + doctor +
               "\nDate: " + date +
               "\nTime: " + time;
    }
}
