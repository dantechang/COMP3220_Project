import clinic.model.Patient;
import clinic.repository.InMemoryPatientRepository;
import clinic.service.PatientService;
import java.time.*;
import java.util.List;

/** Edge-case checks for patient management (D3). Run main(); every line should say PASS. */
public class PatientCheck {
    static int fails = 0;
    static void check(String name, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + name); if (!ok) fails++; }
    static final LocalDate DOB = LocalDate.of(1990, 1, 1);
    static final LocalDate TODAY = LocalDate.of(2026, 12, 2);
    static final String CARD = "9876543217";      // valid check digit
    static final String CARD2 = "1234567897";     // valid check digit
    static final String PH = "519-555-0100";
    static boolean valid(String card, String first, String last, String phone, String email) {
        return Patient.findProblems(card, first, last, DOB, phone, email, TODAY).isEmpty();
    }
    static boolean throwsIAE(Runnable r, String part) {
        try { r.run(); return false; } catch (IllegalArgumentException e) { return e.getMessage().contains(part); }
    }
    static boolean throwsNPE(Runnable r) { try { r.run(); return false; } catch (NullPointerException e) { return true; } }

    public static void main(String[] a) {
        // --- Health card (D3)
        for (String c : List.of(CARD, "9876 543 217", "9876-543-217", "9876543217AB", "9876 543 217 ab", "9876-543-217-AB", CARD2))
            check("health card accepted: [" + c + "]", valid(c, "Ana", "Lee", PH, ""));
        for (String c : List.of("", "   ", "9876543218", "987654321", "98765432170", "9876543217A", "9876543217ABC", "98765X3217", "AB9876543217", "9876543217 12"))
            check("health card rejected: [" + c + "]", !valid(c, "Ana", "Lee", PH, ""));
        Patient withCard = new Patient(1, "9876 543 217 ab", "Ana", "Lee", DOB, PH, "");
        check("health number stored as digits", withCard.getHealthNumber().equals(CARD));
        check("version code stored upper-case", withCard.getVersionCode().equals("AB"));
        check("card display formatted", withCard.getHealthCardDisplay().equals("9876-543-217-AB"));
        Patient reissued = withCard.withContactDetails("9876543217CD", PH, "");
        check("reissued card updates version code (in the copy)", reissued.getVersionCode().equals("CD"));
        check("original object unchanged (immutable)", withCard.getVersionCode().equals("AB"));
        check("other patient's card refused", throwsIAE(() -> withCard.withContactDetails(CARD2 + "ZZ", PH, ""), "does not belong"));
        check("card without version keeps old code", reissued.withContactDetails(CARD, PH, "").getVersionCode().equals("CD"));

        // --- Names
        for (String n : List.of("Ana", "Jean-Luc", "O'Neil", "O’Neil", "Mary Ann", "St. John", "José", "Zoë", "Nguyễn", "  Mary   Ann  "))
            check("name accepted: [" + n + "]", valid(CARD, n, "Lee", PH, ""));
        for (String n : List.of("A--''..", "Ana-", "-Ana", "Ana2", "Ana_Lee", "Ana  -Lee", "'", ".", "Ana@", "x".repeat(51)))
            check("name rejected: [" + (n.length() > 20 ? n.substring(0, 10) + "..." : n) + "]", !valid(CARD, n, "Lee", PH, ""));
        check("name spaces collapsed", new Patient(1, CARD, "  Mary   Ann ", " Lee ", DOB, PH, "").getFullName().equals("Mary Ann Lee"));

        // --- Phones
        for (String p : List.of("5195550100", "519-555-0100", "(519) 555-0100", "519.555.0100", "+1 519 555 0100", "1-519-555-0100"))
            check("phone accepted: " + p, valid(CARD, "Ana", "Lee", p, ""));
        for (String p : List.of("000-000-0000", "119-555-0100", "519-055-0100", "519-155-0100", "((519)))5550100", "519)555(0100",
                                "519+555-0100", "519-555-010", "519-555-01000", "+44 20 7946 0958", "519-abc-0100", "2222222222222222222222"))
            check("phone rejected: " + p, !valid(CARD, "Ana", "Lee", p, ""));

        // --- Emails
        for (String e : List.of("", "ana@example.com", "ana.lee@uwindsor.ca", "ana+clinic@mail.co.uk", "a_b-c@x-y.org"))
            check("email accepted: [" + e + "]", valid(CARD, "Ana", "Lee", PH, e));
        for (String e : List.of("chris0", "ana@x", "ana@x..com", ".ana@x.com", "ana.@x.com", "ana@.x.com", "an a@x.com", "ana@@x.com", "ana@x.c", "a@" + "x".repeat(260) + ".com"))
            check("email rejected: [" + (e.length() > 20 ? e.substring(0, 12) + "..." : e) + "]", !valid(CARD, "Ana", "Lee", PH, e));

        // --- Date of birth
        check("DOB today rejected", Patient.findProblems(CARD, "A", "B", TODAY, PH, "", TODAY).contains("Date of birth must be before today"));
        check("DOB yesterday OK", valid(CARD, "A", "B", PH, "") && Patient.findProblems(CARD, "A", "B", TODAY.minusDays(1), PH, "", TODAY).isEmpty());
        check("DOB 131 years ago rejected", !Patient.findProblems(CARD, "A", "B", TODAY.minusYears(131), PH, "", TODAY).isEmpty());
        BoolList all = new BoolList(Patient.findProblems("123", "A2", "", null, "1", "x", TODAY));
        check("all six problems reported at once", all.size() == 6);

        // --- In-memory repository
        InMemoryPatientRepository repo = new InMemoryPatientRepository();
        repo.add(new Patient(1, CARD, "Ana", "Lee", DOB, PH, ""));
        check("adding a used ID is refused",
              throwsIAE(() -> repo.add(new Patient(1, CARD2, "Bo", "Kim", DOB, PH, "")), "already exists")
              && repo.findById(1).get().getFirstName().equals("Ana"));
        check("adding a used health card is refused",
              throwsIAE(() -> repo.add(new Patient(2, CARD + "XY", "Bo", "Kim", DOB, PH, "")), "already registered"));
        repo.add(new Patient(10, CARD2, "Cy", "Doe", DOB, PH, ""));
        check("nextId stays ahead of added IDs", repo.nextId() == 11);
        check("lookup by health number", repo.findByHealthNumber(CARD).get().getFirstName().equals("Ana"));
        check("unknown health number not found", repo.findByHealthNumber("0000000000").isEmpty());
        check("update of unknown patient refused", throwsIAE(() -> repo.update(new Patient(99, "4532015114", "Z", "Z", DOB, PH, "")), "not stored"));

        // --- Service
        Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 2, 10, 0).atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        PatientService ps = new PatientService(new InMemoryPatientRepository(), clock);
        Patient mary = ps.registerPatient(CARD + "AB", "Mary Ann", "Lee", DOB, PH, "");
        check("registerPatient refuses a registered card",
              throwsIAE(() -> ps.registerPatient("9876 543 217", "Someone", "Else", DOB, "519-555-0199", ""), "already registered") && ps.getAllPatients().size() == 1);
        Patient again = ps.findOrRegisterPatient("9876-543-217", "  MARY   ANN ", "lee", DOB, "519-555-0199", "");
        check("returning patient found by card (spaces/case ignored)", again.equals(mary) && ps.getAllPatients().size() == 1);
        check("returning patient phone updated and saved", stored(ps).getPhone().equals("519-555-0199"));
        ps.findOrRegisterPatient(CARD + "CD", "Mary Ann", "Lee", DOB, PH, "");
        check("returning patient with reissued card: version updated", stored(ps).getVersionCode().equals("CD"));
        check("wrong name with known card refused",
              throwsIAE(() -> ps.findOrRegisterPatient(CARD, "Eve", "Lee", DOB, "519-555-6666", ""), "different name"));
        check("wrong DOB with known card refused",
              throwsIAE(() -> ps.findOrRegisterPatient(CARD, "Mary Ann", "Lee", DOB.plusDays(1), "519-555-6666", ""), "different name"));
        check("refusal does not reveal the real name",
              throwsIAE(() -> ps.findOrRegisterPatient(CARD, "Eve", "Lee", DOB, PH, ""), "different") && !failMessage(ps).contains("Mary"));
        check("refusal leaves contact unchanged", stored(ps).getPhone().equals(PH));
        Patient twin = ps.findOrRegisterPatient(CARD2, "Mary Ann", "Lee", DOB, "519-555-2222", "");
        check("same name + DOB but different card = different patient (D2 merged them)", !twin.equals(mary) && ps.getAllPatients().size() == 2);
        check("blank email keeps old email", ps.findOrRegisterPatient(CARD, "Mary Ann", "Lee", DOB, PH, "m@x.com").equals(mary)
              && ps.findOrRegisterPatient(CARD, "Mary Ann", "Lee", DOB, PH, "").getEmail().equals("m@x.com"));
        check("invalid update leaves record unchanged",
              throwsIAE(() -> ps.findOrRegisterPatient(CARD, "Mary Ann", "Lee", DOB, "123", ""), "10 digits") && stored(ps).getPhone().equals(PH));
        check("failed registration uses no ID", throwsIAE(() -> ps.registerPatient("4532015114", "Bo", "Kim", DOB, "1", ""), "10 digits")
              && ps.registerPatient("4532015114", "Bo", "Kim", DOB, PH, "").getPatientId() == 3);
        check("invalid card never matches an existing patient", ps.findExisting("garbage").isEmpty() && ps.findExisting(null).isEmpty());
        check("null repository refused", throwsNPE(() -> new PatientService(null, clock)));
        check("patients equal by ID", new Patient(5, CARD, "A", "B", DOB, PH, "").equals(new Patient(5, CARD2, "C", "D", DOB, PH, "")));

        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
    }

    /** The patient with CARD as currently stored (Patient objects are immutable copies). */
    static Patient stored(PatientService ps) { return ps.findExisting(CARD).orElseThrow(); }

    static String failMessage(PatientService ps) {
        try { ps.findOrRegisterPatient(CARD, "Eve", "Lee", DOB, PH, ""); return ""; } catch (IllegalArgumentException e) { return e.getMessage(); }
    }
    record BoolList(List<String> items) { int size() { return items.size(); } }
}
