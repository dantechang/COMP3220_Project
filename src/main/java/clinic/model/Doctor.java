package clinic.model;

/**
 * A doctor working at the clinic.
 *
 * D2 changes: fields are final (doctor data is read-only in this system)
 * and the constructor validates its input, like Patient already did.
 */
public class Doctor {

    private final int doctorId;
    private final String firstName;
    private final String lastName;
    private final String specialty;

    public Doctor(int doctorId, String firstName, String lastName, String specialty) {
        if (doctorId <= 0) {
            throw new IllegalArgumentException("Doctor ID must be positive");
        }
        if (isBlank(firstName) || isBlank(lastName)) {
            throw new IllegalArgumentException("Doctor name cannot be empty");
        }
        if (isBlank(specialty)) {
            throw new IllegalArgumentException("Specialty cannot be empty");
        }
        this.doctorId = doctorId;
        this.firstName = firstName.trim();
        this.lastName = lastName.trim();
        this.specialty = specialty.trim();
    }

    public int getDoctorId() {
        return doctorId;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getSpecialty() {
        return specialty;
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }

    private static boolean isBlank(String text) {
        return text == null || text.trim().isEmpty();
    }

    @Override
    public String toString() {
        return "Dr. " + getFullName() + " - " + specialty;
    }
}
