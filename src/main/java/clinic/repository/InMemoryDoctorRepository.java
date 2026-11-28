package clinic.repository;

import clinic.model.Doctor;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Keeps doctors in memory for the current session. */
public class InMemoryDoctorRepository implements DoctorRepository {

    private final Map<Integer, Doctor> doctors = new LinkedHashMap<>();

    @Override
    public void add(Doctor doctor) {
        if (doctor == null) {
            throw new IllegalArgumentException("Doctor cannot be null");
        }
        doctors.put(doctor.getDoctorId(), doctor);
    }

    @Override
    public Optional<Doctor> findById(int doctorId) {
        return Optional.ofNullable(doctors.get(doctorId));
    }

    @Override
    public List<Doctor> findAll() {
        return List.copyOf(doctors.values());
    }
}
