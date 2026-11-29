package clinic.repository;

import clinic.model.Doctor;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Keeps doctors in memory for the current session.
 *
 * D3 change: add() now enforces the clinic's limits instead of silently
 * accepting anything. Doctor objects are read-only (final fields), so a
 * second doctor with an existing ID is treated as an error, not an update:
 * replacing a doctor could orphan appointments that point at the old one.
 */
public class InMemoryDoctorRepository implements DoctorRepository {

    /** Clinic limit from the project specification. */
    public static final int MAX_DOCTORS = 50;

    /** Clinic limit from the project specification. */
    public static final int MAX_SPECIALTIES = 10;

    private final Map<Integer, Doctor> doctors = new LinkedHashMap<>();

    @Override
    public void add(Doctor doctor) {
        if (doctor == null) {
            throw new IllegalArgumentException("Doctor cannot be null");
        }
        if (doctors.containsKey(doctor.getDoctorId())) {
            throw new IllegalArgumentException(
                    "A doctor with ID " + doctor.getDoctorId() + " already exists");
        }
        if (doctors.size() >= MAX_DOCTORS) {
            throw new IllegalStateException(
                    "The clinic cannot have more than " + MAX_DOCTORS + " doctors");
        }
        if (isNewSpecialty(doctor.getSpecialty()) && countSpecialties() >= MAX_SPECIALTIES) {
            throw new IllegalStateException(
                    "The clinic cannot have more than " + MAX_SPECIALTIES + " specialties");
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

    private boolean isNewSpecialty(String specialty) {
        return doctors.values().stream()
                .noneMatch(d -> d.getSpecialty().equalsIgnoreCase(specialty));
    }

    private long countSpecialties() {
        return doctors.values().stream()
                .map(d -> d.getSpecialty().toLowerCase(Locale.ROOT))
                .distinct()
                .count();
    }
}
