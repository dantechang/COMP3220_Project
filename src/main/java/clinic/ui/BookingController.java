package clinic.ui;

import clinic.model.Appointment;
import clinic.model.Doctor;
import clinic.model.Patient;
import clinic.repository.DataAccessException;
import clinic.repository.Transactions;
import clinic.service.AppointmentService;
import clinic.service.BookingException;
import clinic.service.DoctorService;
import clinic.service.PatientService;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;

public class BookingController {
    private final PatientService patients;
    private final AppointmentService appointments;
    private final DoctorService doctors;
    private final Transactions transactions;

    public BookingController(PatientService patients, AppointmentService appointments,
                             DoctorService doctors, Transactions transactions) {
        this.patients = Objects.requireNonNull(patients);
        this.appointments = Objects.requireNonNull(appointments);
        this.doctors = Objects.requireNonNull(doctors);
        this.transactions = Objects.requireNonNull(transactions);
    }

    public BookingResult book(Doctor doctor, String card, String first, String last,
                              LocalDate dob, String phone, String email, LocalDate day, LocalTime time) {
        try {
            return transactions.run(() -> {
                appointments.checkSlotBookable(doctor, day, time);
                patients.findExisting(card).ifPresent(existing -> {
                    patients.verifyIdentity(existing, first, last, dob);
                    appointments.checkPatientFree(existing, day, time);
                });
                Patient patient = patients.findOrRegisterPatient(card, first, last, dob, phone, email);
                Appointment booked = appointments.bookAppointment(patient, doctor, day, time);
                return new BookingResult(true, "Booked: " + booked);
            });
        } catch (DataAccessException e) {
            return BookingResult.error("Your appointment could not be saved. Please try again.");
        } catch (IllegalArgumentException | BookingException e) {
            return BookingResult.error(e.getMessage());
        }
    }

    public BookingResult cancel(Appointment appointment) {
        if (appointment == null) {
            return BookingResult.error("Select an appointment to cancel.");
        }
        try {
            appointments.cancelAppointment(appointment.getAppointmentId());
            return new BookingResult(true, "Appointment cancelled.");
        } catch (DataAccessException e) {
            return BookingResult.error("The cancellation could not be saved. Please try again.");
        } catch (BookingException e) {
            return BookingResult.error(e.getMessage());
        }
    }

    public List<Doctor> getDoctors() {
        return doctors.getAllDoctors();
    }

    public List<String> getSpecialties() {
        return doctors.getSpecialties();
    }

    public List<Doctor> getDoctorsBySpecialty(String specialty) {
        return doctors.getDoctorsBySpecialty(specialty);
    }

    /** One day's appointments for the reception list: all doctors, or only {@code doctor} if chosen. */
    public List<Appointment> getAppointments(LocalDate day, Doctor doctor, boolean includeCancelled) {
        return appointments.getAppointmentsForDay(day, doctor, includeCancelled);
    }

    public boolean isBookableDate(LocalDate day) {
        return appointments.isBookableDate(day);
    }

    public List<LocalTime> getAvailableTimes(Doctor doctor, LocalDate day) {
        return appointments.getAvailableTimes(doctor, day);
    }
}
