package clinic.service;

import clinic.model.Appointment;
import clinic.model.ClinicHours;
import clinic.model.Doctor;
import clinic.model.Patient;
import clinic.repository.AppointmentRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;

/**
 * Appointment booking (business part of D1's AppointmentManager).
 * Storage is delegated to AppointmentRepository.
 *
 * D2: enforces the clinic's booking rules before an appointment is stored:
 * no past slots, only open days and standard slots, no double-booking of a
 * doctor, and no patient in two appointments at the same time.
 */
public class AppointmentService {

    private final AppointmentRepository appointments;
    private final Clock clock;

    public AppointmentService(AppointmentRepository appointments, Clock clock) {
        this.appointments = Objects.requireNonNull(appointments, "appointments");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public Appointment bookAppointment(Patient patient, Doctor doctor,
                                       LocalDate date, LocalTime time) {
        if (patient == null) {
            throw new BookingException("A patient is required");
        }
        checkSlotBookable(doctor, date, time);
        checkPatientFree(patient, date, time);
        Appointment appointment = new Appointment(appointments.nextId(), patient, doctor, date, time);
        appointments.add(appointment);
        return appointment;
    }

    /**
     * Checks the clinic rules for a slot without booking it: in the future,
     * on an open day, a standard slot, and not already taken for this doctor.
     * Throws BookingException with a user-facing message if a rule is broken.
     */
    public void checkSlotBookable(Doctor doctor, LocalDate date, LocalTime time) {
        if (doctor == null || date == null || time == null) {
            throw new BookingException("Doctor, date and time are all required");
        }
        if (!LocalDateTime.of(date, time).isAfter(LocalDateTime.now(clock))) {
            throw new BookingException("That time has already passed. Choose a future slot.");
        }
        if (!ClinicHours.isOpenOn(date)) {
            throw new BookingException("The clinic is closed on " + date.getDayOfWeek()
                    + ". Choose a weekday.");
        }
        if (!ClinicHours.isStandardSlot(time)) {
            throw new BookingException(time + " is not a bookable slot");
        }
        if (isDoctorBooked(doctor, date, time)) {
            throw new BookingException(doctor + " is already booked on " + date + " at " + time
                    + ". Choose another time.");
        }
    }

    /** Throws if the patient already has an active appointment at that date and time. */
    public void checkPatientFree(Patient patient, LocalDate date, LocalTime time) {
        if (hasPatientConflict(patient, date, time)) {
            throw new BookingException(patient.getFullName() + " already has an appointment on "
                    + date + " at " + time);
        }
    }

    /**
     * True if the clinic is open that day and at least one slot is still in the future.
     * (Today stops being bookable once the last slot has started.)
     */
    public boolean isBookableDate(LocalDate date) {
        return date != null && ClinicHours.isOpenOn(date)
                && LocalDateTime.of(date, ClinicHours.getLastSlot()).isAfter(LocalDateTime.now(clock));
    }

    /**
     * Cancels an appointment so its slot can be booked again.
     * The appointment decides whether it may be cancelled; this service loads it,
     * turns a refusal into a user-facing BookingException, and saves the result.
     */
    public Appointment cancelAppointment(int appointmentId) {
        Appointment appointment = appointments.findById(appointmentId)
                .orElseThrow(() -> new BookingException("No appointment with ID " + appointmentId));
        Appointment cancelled;
        try {
            cancelled = appointment.cancel(LocalDateTime.now(clock));
        } catch (IllegalStateException e) {
            throw new BookingException(e.getMessage());
        }
        appointments.update(cancelled); // the stored record is replaced by the cancelled copy
        return cancelled;
    }

    /** Slots for this doctor and day that are still free and in the future. */
    public List<LocalTime> getAvailableTimes(Doctor doctor, LocalDate date) {
        if (doctor == null || !isBookableDate(date)) {
            return List.of();
        }
        LocalDateTime now = LocalDateTime.now(clock);
        return ClinicHours.getStandardSlots().stream()
                .filter(t -> LocalDateTime.of(date, t).isAfter(now))
                .filter(t -> !isDoctorBooked(doctor, date, t))
                .toList();
    }

    /**
     * The receptionist's schedule for one day: every doctor, or only {@code doctor} if not null.
     * Cancelled appointments are included only when asked for. Read-only list, ordered by time.
     * D3: replaces getAllAppointments()/getActiveAppointments(), which loaded every appointment
     * ever made and filtered them in Java.
     */
    public List<Appointment> getAppointmentsForDay(LocalDate date, Doctor doctor, boolean includeCancelled) {
        if (date == null) {
            return List.of();
        }
        return appointments.findForDay(date, doctor == null ? null : doctor.getDoctorId(), includeCancelled);
    }

    public List<LocalTime> getBookableTimes() {
        return ClinicHours.getStandardSlots();
    }

    private boolean isDoctorBooked(Doctor doctor, LocalDate date, LocalTime time) {
        return appointments.findByDoctorAndDate(doctor.getDoctorId(), date).stream()
                .anyMatch(a -> a.occupiesSlot(doctor, date, time));
    }

    private boolean hasPatientConflict(Patient patient, LocalDate date, LocalTime time) {
        // only that day is read, not the patient's whole history
        return appointments.findByPatientAndDate(patient.getPatientId(), date).stream()
                .anyMatch(a -> a.isActive() && a.getDate().equals(date) && a.getTime().equals(time));
    }
}
