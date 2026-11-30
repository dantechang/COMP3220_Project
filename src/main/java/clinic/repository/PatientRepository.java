package clinic.repository;

import clinic.model.Patient;

import java.util.List;
import java.util.Optional;

/**
 * Storage abstraction for patients (replaces D1's PatientRegistry).
 * Services depend on this interface, not on a concrete storage class (DIP).
 *
 * D3: implemented both in memory (tests) and with SQLite (the running app).
 * Lookup is by health number instead of name + date of birth, and update()
 * was added because a database copy does not change when a Patient object does.
 */
public interface PatientRepository {

    /** Reserves the next unused patient ID. */
    int nextId();

    /** Stores a new patient. Throws IllegalArgumentException if the ID or health number is already used. */
    void add(Patient patient);

    /** Saves changed contact details / version code of an existing patient. */
    void update(Patient patient);

    Optional<Patient> findById(int patientId);

    /** Finds the patient with this 10-digit health number. */
    Optional<Patient> findByHealthNumber(String healthNumber);

    /** Number of registered patients. D3: replaces findAll(), which loaded the whole table. */
    int count();
}
