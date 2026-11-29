package clinic.repository;

import clinic.model.Patient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Keeps patients in memory. Used by the tests; the app uses SqlitePatientRepository. */
public class InMemoryPatientRepository implements PatientRepository {

    private final Map<Integer, Patient> patients = new LinkedHashMap<>();
    private int nextId = 1;

    @Override
    public int nextId() {
        return nextId++;
    }

    @Override
    public void add(Patient patient) {
        if (patient == null) {
            throw new IllegalArgumentException("Patient cannot be null");
        }
        if (patients.containsKey(patient.getPatientId())) {
            throw new IllegalArgumentException("A patient with ID " + patient.getPatientId() + " already exists");
        }
        if (findByHealthNumber(patient.getHealthNumber()).isPresent()) {
            throw new IllegalArgumentException("Health card " + patient.getHealthCardDisplay()
                    + " is already registered");
        }
        patients.put(patient.getPatientId(), patient);
        // Keep generated IDs ahead of any ID added directly
        nextId = Math.max(nextId, patient.getPatientId() + 1);
    }

    @Override
    public void update(Patient patient) {
        if (patient == null || !patients.containsKey(patient.getPatientId())) {
            throw new IllegalArgumentException("Cannot update a patient that is not stored");
        }
        patients.put(patient.getPatientId(), patient);
    }

    @Override
    public Optional<Patient> findById(int patientId) {
        return Optional.ofNullable(patients.get(patientId));
    }

    @Override
    public Optional<Patient> findByHealthNumber(String healthNumber) {
        return patients.values().stream()
                .filter(p -> p.getHealthNumber().equals(healthNumber))
                .findFirst();
    }

    @Override
    public List<Patient> findAll() {
        return List.copyOf(patients.values());
    }
}
