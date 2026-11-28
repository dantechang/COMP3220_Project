package clinic.repository;

import clinic.model.Doctor;

import java.util.List;
import java.util.Optional;

/** Storage abstraction for doctors. In D1 doctors were created inside the UI. */
public interface DoctorRepository {

    void add(Doctor doctor);

    Optional<Doctor> findById(int doctorId);

    List<Doctor> findAll();
}
