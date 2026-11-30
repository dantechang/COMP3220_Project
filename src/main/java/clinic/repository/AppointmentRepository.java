package clinic.repository;

import clinic.model.Appointment;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Storage abstraction for appointments (storage part of D1's AppointmentManager). */
public interface AppointmentRepository {

    int nextId();

    void add(Appointment appointment);

    void update(Appointment appointment);

    Optional<Appointment> findById(int appointmentId);

    /** All appointments (any status) for one doctor on one day. */
    List<Appointment> findByDoctorAndDate(int doctorId, LocalDate date);

    /** One patient's appointments (any status) on one day. Used for the patient conflict check. */
    List<Appointment> findByPatientAndDate(int patientId, LocalDate date);

    /**
     * One day's schedule, ordered by time: all doctors, or one doctor if {@code doctorId}
     * is not null; cancelled appointments only when {@code includeCancelled} is true.
     * The filtering happens in storage (in SQL for the database), never by loading
     * every appointment. D3: replaces findAll(), which loaded the whole table.
     */
    List<Appointment> findForDay(LocalDate date, Integer doctorId, boolean includeCancelled);
}
