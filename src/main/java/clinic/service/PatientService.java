package clinic.service;

import clinic.model.Patient;
import clinic.repository.PatientRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Patient registration and returning-patient handling.
 *
 * D2: validation before an ID is used, duplicate protection, shared Clock.
 * D3: patients are recognised by health card number. A card that is already
 * registered must come with the same name and date of birth, otherwise the
 * request is refused, so nobody can change another patient's contact details.
 */
public class PatientService {

    static final String IDENTITY_MISMATCH =
            "This health card is registered under a different name or date of birth. "
            + "Please check the details or ask reception.";

    private final PatientRepository patients;
    private final Clock clock;

    public PatientService(PatientRepository patients, Clock clock) {
        this.patients = Objects.requireNonNull(patients, "patients");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Every problem with these details (empty list = valid), judged against the service's clock. */
    public List<String> findProblems(String healthCard, String firstName, String lastName,
                                     LocalDate dateOfBirth, String phone, String email) {
        return Patient.findProblems(healthCard, firstName, lastName, dateOfBirth, phone, email,
                LocalDate.now(clock));
    }

    /**
     * Creates and stores a new patient. Invalid details, or a health card that is
     * already registered, throw IllegalArgumentException and nothing is stored.
     */
    public Patient registerPatient(String healthCard, String firstName, String lastName,
                                   LocalDate dateOfBirth, String phone, String email) {
        // Validate before taking an ID, so a rejected registration does not use one up
        requireValid(healthCard, firstName, lastName, dateOfBirth, phone, email);
        if (findExisting(healthCard).isPresent()) {
            throw new IllegalArgumentException("This health card is already registered");
        }
        Patient patient = new Patient(patients.nextId(), healthCard, firstName, lastName,
                dateOfBirth, phone, email);
        patients.add(patient);
        return patient;
    }

    /**
     * Returning patient: same health card, same name and date of birth, so the record is
     * reused and the contact details / card version are updated and saved.
     * New health card: a new patient is registered.
     */
    public Patient findOrRegisterPatient(String healthCard, String firstName, String lastName,
                                         LocalDate dateOfBirth, String phone, String email) {
        Optional<Patient> existing = findExisting(healthCard);
        if (existing.isEmpty()) {
            return registerPatient(healthCard, firstName, lastName, dateOfBirth, phone, email);
        }
        Patient patient = existing.get();
        verifyIdentity(patient, firstName, lastName, dateOfBirth);
        requireValid(healthCard, firstName, lastName, dateOfBirth, phone, email);
        // Patient is immutable: build the updated copy, then save it in place of the old record
        Patient updated = patient.withContactDetails(healthCard, phone, email);
        patients.update(updated);
        return updated;
    }

    /** Looks up a returning patient by health card without changing anything. */
    public Optional<Patient> findExisting(String healthCard) {
        String number = Patient.healthNumberOf(healthCard);
        return number.isEmpty() ? Optional.empty() : patients.findByHealthNumber(number);
    }

    /**
     * Throws if the name or date of birth does not match the stored patient.
     * The message does not reveal whose card it is.
     */
    public void verifyIdentity(Patient patient, String firstName, String lastName, LocalDate dateOfBirth) {
        if (!patient.matchesIdentity(firstName, lastName, dateOfBirth)) {
            throw new IllegalArgumentException(IDENTITY_MISMATCH);
        }
    }

    public List<Patient> getAllPatients() {
        return patients.findAll();
    }

    private void requireValid(String healthCard, String firstName, String lastName,
                              LocalDate dateOfBirth, String phone, String email) {
        List<String> problems = findProblems(healthCard, firstName, lastName, dateOfBirth, phone, email);
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(String.join("\n", problems));
        }
    }
}
