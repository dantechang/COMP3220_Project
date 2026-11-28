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
 */
public class Appointment {

    private final int appointmentId;
    private final Patient patient;
    private final Doctor doctor;
    private final LocalDate date;
    private final LocalTime time;
    private AppointmentStatus status;

    public Appointment(int appointmentId, Patient patient, Doctor doctor,
                       LocalDate date, LocalTime time) {
        if (appointmentId <= 0) {
            throw new IllegalArgumentException("Appointment ID must be positive");
        }
        if (patient == null || doctor == null) {
            throw new IllegalArgumentException("An appointment needs a patient and a doctor");
        }
        if (date == null || time == null) {
            throw new IllegalArgumentException("An appointment needs a date and a time");
        }
        this.appointmentId = appointmentId;
        this.patient = patient;
        this.doctor = doctor;
        this.date = date;
        this.time = time;
        this.status = AppointmentStatus.BOOKED;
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
        return status == AppointmentStatus.BOOKED;
    }

    /** Cancels the appointment, which frees its slot. */
    public void cancel() {
        if (!isActive()) {
            throw new IllegalStateException("Appointment " + appointmentId + " is already cancelled");
        }
        status = AppointmentStatus.CANCELLED;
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
