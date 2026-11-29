package clinic.service;

import clinic.model.Doctor;
import clinic.repository.DoctorRepository;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Read access to the clinic's doctors.
 *
 * D3 change: patients browse doctors by specialty, so the service now
 * lists the clinic's specialties and filters doctors by one of them.
 * The UI asks the service instead of filtering the doctor list itself.
 */
public class DoctorService {

    private final DoctorRepository doctors;

    public DoctorService(DoctorRepository doctors) {
        this.doctors = doctors;
    }

    public List<Doctor> getAllDoctors() {
        return doctors.findAll();
    }

    /**
     * Every specialty offered at the clinic, each listed once, in alphabetical order.
     * Specialties that differ only in capitalization count as one; the spelling
     * of the first doctor with that specialty is kept.
     */
    public List<String> getSpecialties() {
        Set<String> specialties = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Doctor doctor : doctors.findAll()) {
            specialties.add(doctor.getSpecialty());
        }
        return List.copyOf(specialties);
    }

    /**
     * The doctors who practise the given specialty (case-insensitive).
     * Returns an empty list if no doctor has that specialty.
     */
    public List<Doctor> getDoctorsBySpecialty(String specialty) {
        if (specialty == null || specialty.isBlank()) {
            throw new IllegalArgumentException("Specialty cannot be empty");
        }
        String wanted = specialty.trim();
        return doctors.findAll().stream()
                .filter(d -> d.getSpecialty().equalsIgnoreCase(wanted))
                .toList();
    }
}
