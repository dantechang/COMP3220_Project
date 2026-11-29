package clinic.repository;

import clinic.model.Appointment;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Storage abstraction for appointments (storage part of D1's AppointmentManager). */
public interface AppointmentRepository {

    int nextId();

    void add(Appointment appointment);

    /** Saves changes to a stored appointment, e.g. after it is cancelled. */
    void update(Appointment appointment);

    Optional<Appointment> findById(int appointmentId);

    /** All appointments (any status) for one doctor on one day. */
    List<Appointment> findByDoctorAndDate(int doctorId, LocalDate date);

    /** All appointments (any status) for one patient. */
    List<Appointment> findByPatient(int patientId);

    /** Read-only snapshot of all appointments. */
    List<Appointment> findAll();
}
