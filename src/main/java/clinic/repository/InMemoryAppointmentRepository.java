package clinic.repository;

import clinic.model.Appointment;

import java.time.LocalDate;
import java.util.Comparator;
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
        if (appointments.putIfAbsent(appointment.getAppointmentId(), appointment) != null) {
            throw new IllegalArgumentException("Appointment ID already exists");
        }
    }

    @Override
    public void update(Appointment appointment) {
        if (appointments.replace(appointment.getAppointmentId(), appointment) == null) {
            throw new IllegalArgumentException("Unknown appointment ID");
        }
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
    public List<Appointment> findByPatientAndDate(int patientId, LocalDate date) {
        return appointments.values().stream()
                .filter(a -> a.getPatient().getPatientId() == patientId && a.getDate().equals(date))
                .toList();
    }

    @Override
    public List<Appointment> findForDay(LocalDate date, Integer doctorId, boolean includeCancelled) {
        return appointments.values().stream()
                .filter(a -> a.getDate().equals(date))
                .filter(a -> doctorId == null || a.getDoctor().getDoctorId() == doctorId)
                .filter(a -> includeCancelled || a.isActive())
                .sorted(Comparator.comparing(Appointment::getTime).thenComparing(Appointment::getAppointmentId))
                .toList();
    }
}
