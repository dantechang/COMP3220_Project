package clinic.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A person registered with the clinic.
 *
 * D2: the ID is final, all details are validated, and the patient formats its
 * own contact information (Information Expert).
 * D3: the patient is identified by their Ontario health card number instead of
 * name + date of birth, which could not tell apart two people with the same
 * name and birthday. The class is immutable: there are no setters, so code that
 * only holds a Patient (e.g. through Appointment.getPatient()) cannot change it.
 * Updated contact details produce a new, validated copy that PatientService saves.
 */
public class Patient {

    /**
     * Letters, with single separators between parts:
     * "Ana", "Jean-Luc", "O'Neil", "Mary Ann", "St. John", "José".
     * Rejects digits, symbols, and separators at the start/end or repeated ("A--", "Ana-").
     */
    private static final Pattern NAME =
            Pattern.compile("\\p{L}+(?:(?:[ '’-]|\\. ?)\\p{L}+)*\\.?");
    private static final int MAX_NAME_LENGTH = 50;

    /** local-part@domain.tld, no spaces, no ".." and no dot at the start/end of a part. */
    private static final Pattern EMAIL = Pattern.compile(
            "[A-Za-z0-9_%+-]+(?:\\.[A-Za-z0-9_%+-]+)*@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}");
    private static final int MAX_EMAIL_LENGTH = 254;

    /** Optional leading +, then digits with spaces, dots, dashes or brackets. */
    private static final Pattern PHONE_CHARS = Pattern.compile("\\+?[0-9 ().-]+");

    /** Ontario health card: 10 digits (spaces/dashes allowed), optional 2-letter version code. */
    private static final Pattern HEALTH_CARD = Pattern.compile("([0-9][0-9 -]*[0-9])\\s*-?\\s*([A-Za-z]{2})?");

    private static final int MAX_AGE_YEARS = 130;

    private final int patientId;
    private final String healthNumber;
    private final String versionCode;
    private final String firstName;
    private final String lastName;
    private final LocalDate dateOfBirth;
    private final String phone;
    private final String email;

    /**
     * @param healthCard health card as typed, e.g. "9876 543 217 AB" or "9876543217"
     */
    public Patient(int patientId, String healthCard, String firstName, String lastName,
                   LocalDate dateOfBirth, String phone, String email) {

        if (patientId <= 0) {
            throw new IllegalArgumentException("Patient ID must be positive");
        }
        // Date-dependent rules (DOB before today) are checked by PatientService with its Clock
        List<String> problems = findProblems(healthCard, firstName, lastName, dateOfBirth, phone, email, null);
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(String.join("\n", problems));
        }

        this.patientId = patientId;
        this.healthNumber = healthNumberOf(healthCard);
        this.versionCode = versionCodeOf(healthCard);
        this.firstName = normalizeName(firstName);
        this.lastName = normalizeName(lastName);
        this.dateOfBirth = dateOfBirth;
        this.phone = formatPhone(phone);
        this.email = email == null ? "" : email.trim();
    }

    public int getPatientId() {
        return patientId;
    }

    /** The 10-digit health number. It identifies the patient and never changes. */
    public String getHealthNumber() {
        return healthNumber;
    }

    /** Two-letter version code of the current card, or "" if none was given. */
    public String getVersionCode() {
        return versionCode;
    }

    /** Health card formatted for display, e.g. 9876-543-217-AB. */
    public String getHealthCardDisplay() {
        String number = healthNumber.substring(0, 4) + "-" + healthNumber.substring(4, 7)
                + "-" + healthNumber.substring(7);
        return versionCode.isEmpty() ? number : number + "-" + versionCode;
    }

    /**
     * Returns a copy with new contact details, for a returning patient.
     * The ID, health number, name and date of birth never change.
     * <ul>
     *   <li>phone: replaced (required);</li>
     *   <li>email: replaced if given; a blank email keeps the saved one;</li>
     *   <li>version code: replaced if the card shows one (a reissued card
     *       keeps the health number but gets a new version code).</li>
     * </ul>
     * Throws IllegalArgumentException if the card is a different patient's or a detail is invalid.
     */
    public Patient withContactDetails(String healthCard, String newPhone, String newEmail) {
        if (!healthNumber.equals(healthNumberOf(healthCard))) {
            throw new IllegalArgumentException("Health card does not belong to patient " + patientId);
        }
        String card = versionCodeOf(healthCard).isEmpty() ? healthNumber + versionCode : healthCard;
        String keptEmail = newEmail == null || newEmail.isBlank() ? email : newEmail;
        return new Patient(patientId, card, firstName, lastName, dateOfBirth, newPhone, keptEmail);
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    /** True if the name and date of birth match this patient (case and extra spaces ignored). */
    public boolean matchesIdentity(String first, String last, LocalDate dob) {
        return firstName.equalsIgnoreCase(normalizeName(first))
                && lastName.equalsIgnoreCase(normalizeName(last))
                && dateOfBirth.equals(dob);
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    /** Phone, plus email when one was given. Single place this format is defined. */
    public String getContactInfo() {
        return email.isEmpty() ? phone : phone + ", " + email;
    }

    /**
     * Checks all patient details at once and returns every problem found
     * (empty list = valid), so the user can fix them all in one go.
     * {@code today} is passed in so the services can use one shared clock;
     * {@code null} skips the checks that depend on the current date.
     */
    public static List<String> findProblems(String healthCard, String firstName, String lastName,
                                            LocalDate dateOfBirth, String phone, String email,
                                            LocalDate today) {
        List<String> problems = new ArrayList<>();
        addIfPresent(problems, healthCardProblem(healthCard));
        addIfPresent(problems, nameProblem(firstName, "First name"));
        addIfPresent(problems, nameProblem(lastName, "Last name"));
        if (dateOfBirth == null) {
            problems.add("Date of birth is required");
        } else if (today != null && !dateOfBirth.isBefore(today)) {
            problems.add("Date of birth must be before today");
        } else if (today != null && dateOfBirth.isBefore(today.minusYears(MAX_AGE_YEARS))) {
            problems.add("Date of birth is too far in the past");
        }
        addIfPresent(problems, phoneProblem(phone));
        addIfPresent(problems, emailProblem(email));
        return problems;
    }

    /**
     * The 10-digit health number from a typed card ("9876 543 217 AB" gives "9876543217"),
     * or "" if the text is not a well-formed card.
     */
    public static String healthNumberOf(String healthCard) {
        if (healthCard == null) {
            return "";
        }
        var m = HEALTH_CARD.matcher(healthCard.trim());
        return m.matches() ? m.group(1).replaceAll("\\D", "") : "";
    }

    private static String versionCodeOf(String healthCard) {
        var m = HEALTH_CARD.matcher(healthCard == null ? "" : healthCard.trim());
        return m.matches() && m.group(2) != null ? m.group(2).toUpperCase() : "";
    }

    private static String healthCardProblem(String healthCard) {
        if (healthCard == null || healthCard.isBlank()) {
            return "Health card number is required";
        }
        String number = healthNumberOf(healthCard);
        if (number.length() != 10) {
            return "Health card must be 10 digits, optionally followed by a 2-letter version code "
                    + "(e.g. 9876 543 217 AB)";
        }
        if (!passesLuhnCheck(number)) {
            return "Health card number is not valid. Please check the digits.";
        }
        return null;
    }

    /** Ontario health numbers end in a check digit computed with the Luhn (mod 10) algorithm. */
    static boolean passesLuhnCheck(String digits) {
        int sum = 0;
        for (int i = 0; i < digits.length(); i++) {
            int d = digits.charAt(digits.length() - 1 - i) - '0';
            if (i % 2 == 1) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
        }
        return sum % 10 == 0;
    }

    /**
     * Trims and collapses repeated spaces, so "  Mary   Ann " is stored and
     * compared as "Mary Ann".
     */
    public static String normalizeName(String name) {
        return name == null ? "" : name.trim().replaceAll("\\s+", " ");
    }

    private static String nameProblem(String name, String label) {
        String value = normalizeName(name);
        if (value.isEmpty()) {
            return label + " cannot be empty";
        }
        if (value.length() > MAX_NAME_LENGTH) {
            return label + " must be at most " + MAX_NAME_LENGTH + " characters";
        }
        if (!NAME.matcher(value).matches()) {
            return label + " can only contain letters, with single spaces, - or ' between parts";
        }
        return null;
    }

    private static String phoneProblem(String phone) {
        if (phone == null || phone.isBlank()) {
            return "Phone number cannot be empty";
        }
        if (!PHONE_CHARS.matcher(phone.trim()).matches() || !bracketsBalanced(phone)) {
            return "Phone number can only contain digits, spaces, ( ) - and a leading +";
        }
        String digits = phoneDigits(phone);
        if (digits.length() != 10) {
            return "Phone number must have 10 digits, e.g. 519-555-0100";
        }
        // North American numbers: area code and exchange cannot start with 0 or 1
        if (digits.charAt(0) < '2' || digits.charAt(3) < '2') {
            return "Phone number is not a valid North American number";
        }
        return null;
    }

    private static String emailProblem(String email) {
        String value = email == null ? "" : email.trim();
        if (value.length() > MAX_EMAIL_LENGTH) {
            return "Email is too long";
        }
        if (!value.isEmpty() && !EMAIL.matcher(value).matches()) {
            return "Email must look like name@example.com (or leave it empty)";
        }
        return null;
    }

    /**
     * Accepts a 10-digit North American number in any common format
     * (5195550100, 519-555-0100, (519) 555-0100, +1 519 555 0100)
     * and returns it as 519-555-0100. Only called after phoneProblem() found no problem.
     */
    private static String formatPhone(String phone) {
        String digits = phoneDigits(phone);
        return digits.substring(0, 3) + "-" + digits.substring(3, 6) + "-" + digits.substring(6);
    }

    /** Digits only, without a leading North American "1" country code. */
    private static String phoneDigits(String phone) {
        String digits = phone.replaceAll("\\D", "");
        return digits.length() == 11 && digits.startsWith("1") ? digits.substring(1) : digits;
    }

    /** At most one "(...)" pair, opened before it is closed. */
    private static boolean bracketsBalanced(String phone) {
        long open = phone.chars().filter(c -> c == '(').count();
        long close = phone.chars().filter(c -> c == ')').count();
        if (open == 0 && close == 0) {
            return true;
        }
        return open == 1 && close == 1 && phone.indexOf('(') < phone.indexOf(')');
    }

    private static void addIfPresent(List<String> problems, String problem) {
        if (problem != null) {
            problems.add(problem);
        }
    }

    /** Two Patient objects are the same patient when they have the same ID. */
    @Override
    public boolean equals(Object other) {
        return other instanceof Patient p && p.patientId == patientId;
    }

    @Override
    public int hashCode() {
        return Objects.hash(patientId);
    }

    @Override
    public String toString() {
        return patientId + " - " + getFullName() + " (DOB " + dateOfBirth + ")";
    }
}
