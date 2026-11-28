package clinic.service;

import clinic.model.Doctor;
import clinic.repository.DoctorRepository;

import java.util.List;

/** Read access to the clinic's doctors. */
public class DoctorService {

    private final DoctorRepository doctors;

    public DoctorService(DoctorRepository doctors) {
        this.doctors = doctors;
    }

    public List<Doctor> getAllDoctors() {
        return doctors.findAll();
    }
}
