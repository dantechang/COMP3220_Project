package clinic.repository;

import clinic.model.Appointment;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Keeps appointments in memory for the current session. */
public class InMemoryAppointmentRepository implements AppointmentRepository {

    private final Map<Integer, Appointment> appointments = new LinkedHashMap<>();
    private int nextId = 1;

    @Override
    public int nextId() {
        return nextId++;
    }

    @Override
    public void add(Appointment appointment) {
        if (appointment == null) {
            throw new IllegalArgumentException("Appointment cannot be null");
        }
        appointments.put(appointment.getAppointmentId(), appointment);
    }

    @Override
    public void update(Appointment appointment) {
        if (appointment == null || !appointments.containsKey(appointment.getAppointmentId())) {
            throw new IllegalArgumentException("No stored appointment to update");
        }
        appointments.put(appointment.getAppointmentId(), appointment);
    }

    @Override
    public Optional<Appointment> findById(int appointmentId) {
        return Optional.ofNullable(appointments.get(appointmentId));
    }

    @Override
    public List<Appointment> findByDoctorAndDate(int doctorId, LocalDate date) {
        return appointments.values().stream()
                .filter(a -> a.getDoctor().getDoctorId() == doctorId && a.getDate().equals(date))
                .toList();
    }

    @Override
    public List<Appointment> findByPatient(int patientId) {
        return appointments.values().stream()
                .filter(a -> a.getPatient().getPatientId() == patientId)
                .toList();
    }

    /** Returns a copy, so callers cannot change stored data (fixes D1's leaked list). */
    @Override
    public List<Appointment> findAll() {
        return List.copyOf(appointments.values());
    }
}
