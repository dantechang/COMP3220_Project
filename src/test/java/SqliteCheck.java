import clinic.model.*;
import clinic.service.AppointmentService;
import clinic.service.BookingException;
import clinic.repository.*;
import clinic.service.PatientService;
import java.nio.file.*;
import java.time.*;
import java.util.List;

/** Checks that SqlitePatientRepository behaves like the in-memory one AND keeps data after reopening. */
public class SqliteCheck {
    static int fails = 0;
    static void check(String name, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + name); if (!ok) fails++; }
    static boolean throwsIAE(Runnable r, String part) {
        try { r.run(); return false; } catch (IllegalArgumentException e) { return e.getMessage().contains(part); }
    }

    static boolean throwsNpe(Runnable r) { try { r.run(); return false; } catch (NullPointerException e) { return true; } }
    static boolean throwsDae(Runnable r) { try { r.run(); return false; } catch (DataAccessException e) { return true; } }

    public static void main(String[] a) throws Exception {
        LocalDate dob = LocalDate.of(1990, 1, 1);
        Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 2, 10, 0).atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        Path dir = Files.createTempDirectory("clinic");
        Path file = dir.resolve("sub/clinic.db");

        // --- First run: register patients
        try (Database db = new Database(file)) {
            PatientService ps = new PatientService(new SqlitePatientRepository(db), clock);
            ps.registerPatient("9876 543 217 AB", "Jean-Luc", "O'Neil", dob, "(519) 555-0100", "jl@uwindsor.ca");
            ps.registerPatient("1234567897", "Ana", "Lee", dob, "519-555-0101", "");
            check("database file and folder created", Files.exists(file));
            check("2 patients stored", ps.countPatients() == 2);
            check("apostrophe in name stored safely", ps.findExisting("9876543217").orElseThrow().getLastName().equals("O'Neil"));
            check("duplicate card refused by repository",
                  throwsIAE(() -> new SqlitePatientRepository(db).add(new Patient(50, "9876543217", "X", "Y", dob, "519-555-0102", "")), "already registered"));
        }

        // --- Second run: reopen the same file
        try (Database db = new Database(file)) {
            SqlitePatientRepository repo = new SqlitePatientRepository(db);
            PatientService ps = new PatientService(repo, clock);
            check("patients still there after reopening", ps.countPatients() == 2);
            Patient jl = repo.findByHealthNumber("9876543217").orElseThrow();
            check("all fields reloaded", jl.getFullName().equals("Jean-Luc O'Neil") && jl.getDateOfBirth().equals(dob)
                  && jl.getPhone().equals("519-555-0100") && jl.getEmail().equals("jl@uwindsor.ca")
                  && jl.getVersionCode().equals("AB") && jl.getPatientId() == 1);
            check("IDs continue after reopening", repo.nextId() == 3);
            Patient back = ps.findOrRegisterPatient("9876543217CD", "jean-luc", "o'neil", dob, "519-555-0199", "new@mail.com");
            check("returning patient recognised from database", back.getPatientId() == 1 && ps.countPatients() == 2);
            check("wrong name refused for stored card",
                  throwsIAE(() -> ps.findOrRegisterPatient("9876543217", "Eve", "X", dob, "519-555-0100", ""), "different name"));
            check("SQL-looking text is just data", repo.findByHealthNumber("' OR '1'='1").isEmpty());
        }

        // --- Third run: the update was saved
        try (Database db = new Database(file)) {
            Patient jl = new SqlitePatientRepository(db).findById(1).orElseThrow();
            check("updated phone/email/version saved to disk", jl.getPhone().equals("519-555-0199")
                  && jl.getEmail().equals("new@mail.com") && jl.getVersionCode().equals("CD"));
        }

        // --- Appointments: book and cancel, then reopen
        DoctorRepository docs = new InMemoryDoctorRepository(); SampleData.loadDoctors(docs);
        Doctor marsh = docs.findById(1).orElseThrow(), wilson = docs.findById(2).orElseThrow();
        LocalDate thu = LocalDate.of(2026, 12, 3);
        LocalTime nine = LocalTime.of(9, 0), ten = LocalTime.of(10, 0);
        try (Database db = new Database(file)) {
            PatientRepository pr = new SqlitePatientRepository(db);
            AppointmentService as = new AppointmentService(new SqliteAppointmentRepository(db, pr, docs), clock);
            Patient jl = pr.findById(1).orElseThrow(), ana = pr.findById(2).orElseThrow();
            Appointment a1 = as.bookAppointment(jl, marsh, thu, nine);
            Appointment a2 = as.bookAppointment(ana, wilson, thu, nine);
            as.bookAppointment(ana, marsh, thu, ten);
            as.cancelAppointment(a2.getAppointmentId());
            check("3 appointments stored, IDs 1-3", as.getAppointmentsForDay(thu, null, true).size() == 3 && a1.getAppointmentId() == 1);
        }
        try (Database db = new Database(file)) {
            PatientRepository pr = new SqlitePatientRepository(db);
            SqliteAppointmentRepository ar = new SqliteAppointmentRepository(db, pr, docs);
            AppointmentService as = new AppointmentService(ar, clock);
            List<Appointment> all = as.getAppointmentsForDay(thu, null, true);
            check("appointments still there after reopening", all.size() == 3);
            Appointment r1 = ar.findById(1).orElseThrow();
            check("appointment fields reloaded", r1.getPatient().getFullName().equals("Jean-Luc O'Neil")
                  && r1.getDoctor().getDoctorId() == 1 && r1.getDate().equals(thu) && r1.getTime().equals(nine));
            check("cancellation saved", ar.findById(2).orElseThrow().getStatus() == AppointmentStatus.CANCELLED
                  && as.getAppointmentsForDay(thu, null, false).size() == 2);
            check("cancelled slot is free after reopening", as.getAvailableTimes(wilson, thu).contains(nine));
            check("booked slot still blocked after reopening", !as.getAvailableTimes(marsh, thu).contains(nine));
            boolean blocked = false;
            try { as.bookAppointment(pr.findById(2).orElseThrow(), marsh, thu, nine); } catch (BookingException e) { blocked = e.getMessage().contains("already booked"); }
            check("double-booking refused after reopening", blocked);
            check("cancelled slot can be rebooked; IDs continue after reopening (next is 4)",
                  as.bookAppointment(pr.findById(2).orElseThrow(), wilson, thu, nine).getAppointmentId() == 4);
            // Bypass the service: the database index itself refuses a second BOOKED row for a doctor slot
            boolean dbGuard = false;
            try { ar.add(new Appointment(99, pr.findById(1).orElseThrow(), wilson, thu, nine)); }
            catch (DataAccessException e) { dbGuard = e.getMessage().contains("already taken"); }
            check("database index blocks a double-booking even without the service", dbGuard && ar.findById(99).isEmpty());
            check("same patient same time also blocked by index", throwsDae(() ->
                  ar.add(new Appointment(98, pr.findById(1).orElseThrow(), wilson, thu, nine))));
            check("unknown doctor on load reported", throwsDae(() -> {
                  InMemoryDoctorRepository none = new InMemoryDoctorRepository();
                  new SqliteAppointmentRepository(db, pr, none).findForDay(thu, null, true); }));
        }

        // --- Transactions: a failed booking leaves nothing behind
        try (Database db = Database.inMemory()) {
            PatientRepository pr = new SqlitePatientRepository(db);
            PatientService ps = new PatientService(pr, clock);
            ps.registerPatient("1234567897", "Ana", "Lee", dob, "519-555-0101", "");

            boolean rolledBack = false;
            try { db.run(() -> { ps.registerPatient("9876543217", "Bo", "Kim", dob, "519-555-0102", ""); throw new BookingException("boom"); }); }
            catch (BookingException e) { rolledBack = pr.findByHealthNumber("9876543217").isEmpty(); }
            check("transaction: new patient undone when a later step fails", rolledBack);

            try { db.run(() -> { ps.findOrRegisterPatient("1234567897", "Ana", "Lee", dob, "519-555-9999", "x@y.com"); throw new BookingException("boom"); }); }
            catch (BookingException e) { }
            Patient ana = pr.findByHealthNumber("1234567897").orElseThrow();
            check("transaction: contact update undone when a later step fails", ana.getPhone().equals("519-555-0101") && ana.getEmail().isEmpty());
            check("transaction: success is saved", db.run(() -> ps.registerPatient("4532015114", "Cy", "Doe", dob, "519-555-0103", "")) != null
                  && pr.findByHealthNumber("4532015114").isPresent());

            // End to end: the appointment save fails AFTER the new patient was registered
            AppointmentRepository failing = new SqliteAppointmentRepository(db, pr, docs) {
                @Override public void add(Appointment a) { throw new DataAccessException("disk full (simulated)", null); }
            };
            clinic.ui.BookingController c = new clinic.ui.BookingController(ps, new AppointmentService(failing, clock),
                    new clinic.service.DoctorService(docs), db);
            clinic.ui.BookingResult r = c.book(marsh, "4024007108", "Dee", "Ray", dob, "519-555-0104", "", thu, nine);
            check("failed save reported to the user", !r.success() && r.message().contains("could not be saved"));
            check("failed save left no half-registered patient", pr.findByHealthNumber("4024007108").isEmpty());
            check("database still usable after a rollback", pr.count() == 2);
        }

        // --- Corrupted saved data gives a clear error, not a crash
        try (Database db = Database.inMemory()) {
            PatientRepository pr = new SqlitePatientRepository(db);
            new PatientService(pr, clock).registerPatient("1234567897", "Ana", "Lee", dob, "519-555-0101", "");
            try (var st = db.connection().createStatement()) {
                st.execute("INSERT INTO appointments VALUES (1, 1, 1, 'not-a-date', '09:00', 'BOOKED')");
                st.execute("UPDATE patients SET phone = 'garbage' WHERE patient_id = 1");
            }
            check("bad appointment row reported as DataAccessException", throwsDae(() ->
                  new SqliteAppointmentRepository(db, new SqlitePatientRepository(db), docs).findById(1)));
            boolean clear = false;
            try { pr.findById(1); } catch (DataAccessException e) { clear = e.getMessage().contains("patient 1 is not valid"); }
            check("bad patient row reported with its ID", clear);
        }

        // --- In-memory database for tests
        try (Database mem = Database.inMemory()) {
            SqlitePatientRepository repo = new SqlitePatientRepository(mem);
            check("in-memory database starts empty", repo.count() == 0 && repo.nextId() == 1);
            check("update of unknown patient refused", throwsIAE(() -> repo.update(new Patient(9, "9876543217", "A", "B", dob, "519-555-0100", "")), "not stored"));
        }

        // --- Bad location gives a clear error, not a crash with a JDBC trace
        Path blocker = dir.resolve("blocker"); Files.writeString(blocker, "x");
        try { new Database(blocker.resolve("clinic.db")); check("unusable path reported", false); }
        catch (DataAccessException e) { check("unusable path reported as DataAccessException", e.getMessage().contains("Could not open")); }

        check("AppointmentService refuses null repository", throwsNpe(() -> new AppointmentService(null, clock)));
        check("BookingController refuses null transactions", throwsNpe(() -> new clinic.ui.BookingController(
                new PatientService(new InMemoryPatientRepository(), clock),
                new AppointmentService(new InMemoryAppointmentRepository(), clock),
                new clinic.service.DoctorService(new InMemoryDoctorRepository()), null)));

        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
    }
}
