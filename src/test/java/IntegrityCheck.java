import clinic.model.*;
import clinic.repository.*;
import clinic.service.*;
import clinic.ui.BookingController;
import clinic.ui.BookingResult;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.*;
import java.util.Arrays;
import java.util.List;

/**
 * Patient and appointment integrity (D3), one section per task:
 *  1. encapsulation leaks   2. cancellation behaviour
 *  3. patient registration during failed bookings   4. validation + cancellation end to end.
 * Runs every booking scenario against in-memory storage AND SQLite.
 */
public class IntegrityCheck {
    static int fails = 0;
    static void check(String name, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + name); if (!ok) fails++; }

    static final Clock CLOCK = Clock.fixed(LocalDateTime.of(2026, 12, 2, 10, 30).atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
    static final LocalDateTime NOW = LocalDateTime.now(CLOCK);           // Wednesday 2026-12-02 10:30
    static final LocalDate THU = LocalDate.of(2026, 12, 3), WED = LocalDate.of(2026, 12, 2);
    static final LocalTime NINE = LocalTime.of(9, 0), ELEVEN = LocalTime.of(11, 0);
    static final LocalDate DOB = LocalDate.of(1990, 1, 1);
    static final String ANA = "9876543217", BO = "1234567897", CY = "4532015114", PH = "519-555-0100";

    public static void main(String[] a) {
        encapsulation();
        cancellationRules();
        for (boolean sqlite : List.of(false, true)) {
            System.out.println("--- booking scenarios, storage: " + (sqlite ? "SQLite" : "in memory"));
            failedBookings(sqlite);
            cancellationFlow(sqlite);
        }
        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
    }

    // ---------------------------------------------------------------- 1. encapsulation
    static void encapsulation() {
        System.out.println("--- 1. encapsulation");
        for (Class<?> c : List.of(Patient.class, Appointment.class, Doctor.class)) {
            boolean allFinal = Arrays.stream(c.getDeclaredFields())
                    .filter(f -> !Modifier.isStatic(f.getModifiers()))
                    .allMatch(f -> Modifier.isPrivate(f.getModifiers()) && Modifier.isFinal(f.getModifiers()));
            check(c.getSimpleName() + ": every field private final", allFinal);
            List<String> setters = Arrays.stream(c.getMethods())
                    .filter(m -> m.getDeclaringClass() == c && !Modifier.isStatic(m.getModifiers()))
                    .filter(m -> m.getName().startsWith("set") || (m.getReturnType() == void.class))
                    .map(Method::getName).toList();
            check(c.getSimpleName() + ": no public setters or void mutators " + setters, setters.isEmpty());
        }
        Patient p = new Patient(1, ANA + "AB", "Ana", "Lee", DOB, PH, "a@x.com");
        Patient q = p.withContactDetails(ANA + "CD", "519-555-0199", "");
        check("updating a patient returns a copy; original unchanged",
              p.getPhone().equals(PH) && p.getVersionCode().equals("AB") && q.getPhone().equals("519-555-0199")
              && q.getVersionCode().equals("CD") && q.getEmail().equals("a@x.com") && q.equals(p));
        Doctor d = new Doctor(1, "Sarah", "Marsh", "Internal Medicine");
        Appointment appt = new Appointment(1, p, d, THU, NINE);
        Appointment cancelled = appt.cancel(NOW);
        check("cancelling returns a copy; original still BOOKED", appt.isActive() && !cancelled.isActive()
              && cancelled.getAppointmentId() == 1 && cancelled.getPatient().equals(p));
        boolean ro = false;
        try { new InMemoryAppointmentRepository().findForDay(THU, null, true).add(appt); } catch (UnsupportedOperationException e) { ro = true; }
        check("repository lists are read-only", ro);
        boolean slotsRo = false;
        try { ClinicHours.getStandardSlots().clear(); } catch (UnsupportedOperationException e) { slotsRo = true; }
        check("clinic slots list is read-only", slotsRo);
    }

    // ---------------------------------------------------------------- 2. cancellation rules (Appointment itself)
    static void cancellationRules() {
        System.out.println("--- 2. cancellation rules");
        Patient p = new Patient(1, ANA, "Ana", "Lee", DOB, PH, "");
        Doctor d = new Doctor(1, "Sarah", "Marsh", "Internal Medicine");
        Appointment future = new Appointment(1, p, d, THU, NINE);
        check("future appointment can be cancelled", future.cancel(NOW).getStatus() == AppointmentStatus.CANCELLED);
        check("cancel twice refused", refused(() -> future.cancel(NOW).cancel(NOW), "already cancelled"));
        Appointment atNow = new Appointment(2, p, d, WED, LocalTime.of(10, 30));
        check("appointment starting right now cannot be cancelled", refused(() -> atNow.cancel(NOW), "already started"));
        Appointment past = new Appointment(3, p, d, WED, NINE);
        check("past appointment cannot be cancelled", refused(() -> past.cancel(NOW), "already started"));
        Appointment soon = new Appointment(4, p, d, WED, ELEVEN);
        check("appointment later today can be cancelled", !soon.cancel(NOW).isActive());
        check("one minute before start can be cancelled", !soon.cancel(LocalDateTime.of(WED, LocalTime.of(10, 59))).isActive());
        check("cancelled appointment no longer occupies its slot", !future.cancel(NOW).occupiesSlot(d, THU, NINE) && future.occupiesSlot(d, THU, NINE));
        check("status is one-way: BOOKED active, CANCELLED not", AppointmentStatus.BOOKED.isActive() && !AppointmentStatus.CANCELLED.isActive());
    }

    // ---------------------------------------------------------------- 3. patient registration during failed bookings
    static void failedBookings(boolean sqlite) {
        Setup s = new Setup(sqlite);
        Doctor marsh = s.doc(1), wilson = s.doc(2);
        check("setup: Ana books Marsh Thu 09:00", s.c.book(marsh, ANA, "Ana", "Lee", DOB, PH, "", THU, NINE).success());

        // a) slot already taken -> new patient NOT registered
        BookingResult r = s.c.book(marsh, BO, "Bo", "Kim", DOB, "519-555-0102", "", THU, NINE);
        check("taken slot refused", !r.success() && r.message().contains("already booked"));
        check("taken slot: Bo not registered", s.ps.findExisting(BO).isEmpty() && s.ps.countPatients() == 1);

        // b) past slot / weekend -> not registered
        check("past slot: Bo not registered", !s.c.book(wilson, BO, "Bo", "Kim", DOB, "519-555-0102", "", WED, NINE).success() && s.ps.findExisting(BO).isEmpty());
        check("weekend: Bo not registered", !s.c.book(wilson, BO, "Bo", "Kim", DOB, "519-555-0102", "", LocalDate.of(2026, 12, 5), NINE).success() && s.ps.findExisting(BO).isEmpty());

        // c) invalid details -> not registered, no ID used
        check("invalid phone: Bo not registered", !s.c.book(wilson, BO, "Bo", "Kim", DOB, "123", "", THU, NINE).success() && s.ps.findExisting(BO).isEmpty());

        // d) returning patient double-booked -> contact NOT updated
        r = s.c.book(wilson, ANA, "Ana", "Lee", DOB, "519-555-7777", "new@x.com", THU, NINE);
        Patient ana = s.ps.findExisting(ANA).orElseThrow();
        check("returning patient clash refused", !r.success() && r.message().contains("already has an appointment"));
        check("clash: Ana's phone/email unchanged", ana.getPhone().equals(PH) && ana.getEmail().isEmpty());

        // e) wrong name on a known card -> nothing changed, real name not revealed
        r = s.c.book(wilson, ANA, "Eve", "Lee", DOB, "519-555-6666", "", THU, ELEVEN);
        check("wrong name on known card refused without revealing the owner", !r.success() && !r.message().contains("Ana"));
        check("wrong name: Ana's record unchanged", s.ps.findExisting(ANA).orElseThrow().getPhone().equals(PH));

        // f) a successful booking after all the failures gets the next ID (none were used up)
        check("successful booking: Bo registered as patient 2", s.c.book(wilson, BO, "Bo", "Kim", DOB, "519-555-0102", "", THU, NINE).success()
              && s.ps.findExisting(BO).orElseThrow().getPatientId() == 2);

        // g) storage fails while saving the appointment -> new patient rolled back (SQLite only: memory has no rollback)
        if (sqlite) {
            AppointmentRepository broken = new SqliteAppointmentRepository(s.db, s.pr, s.docs) {
                @Override public void add(Appointment x) { throw new DataAccessException("disk full (simulated)", null); }
            };
            BookingController c2 = new BookingController(s.ps, new AppointmentService(broken, CLOCK), new DoctorService(s.docs), s.db);
            r = c2.book(marsh, CY, "Cy", "Doe", DOB, "519-555-0103", "", THU, ELEVEN);
            check("save failure reported", !r.success() && r.message().contains("could not be saved"));
            check("save failure: Cy rolled back", s.ps.findExisting(CY).isEmpty());
            r = c2.book(marsh, ANA, "Ana", "Lee", DOB, "519-555-8888", "", THU, ELEVEN);
            check("save failure: Ana's contact update rolled back", !r.success() && s.ps.findExisting(ANA).orElseThrow().getPhone().equals(PH));
        }
        s.close();
    }

    // ---------------------------------------------------------------- 4. cancellation end to end
    static void cancellationFlow(boolean sqlite) {
        Setup s = new Setup(sqlite);
        Doctor marsh = s.doc(1);
        s.c.book(marsh, ANA, "Ana", "Lee", DOB, PH, "", THU, NINE);
        s.c.book(marsh, BO, "Bo", "Kim", DOB, "519-555-0102", "", THU, ELEVEN);
        Appointment first = s.c.getAppointments(THU, null, false).get(0);

        BookingResult r = s.c.cancel(first);
        check("cancel through controller", r.success());
        check("cancelled status saved", statusOf(s, 1) == AppointmentStatus.CANCELLED);
        check("other appointment untouched", statusOf(s, 2) == AppointmentStatus.BOOKED);
        check("list without cancelled shows 1, with cancelled shows 2",
              s.c.getAppointments(THU, null, false).size() == 1 && s.c.getAppointments(THU, null, true).size() == 2);
        check("cancel the same (stale) list item again refused", !s.c.cancel(first).success() && s.c.cancel(first).message().contains("already cancelled"));
        check("freed slot offered again", s.c.getAvailableTimes(marsh, THU).contains(NINE));
        check("same patient can rebook the freed slot", s.c.book(marsh, ANA, "Ana", "Lee", DOB, PH, "", THU, NINE).success());
        check("nothing selected", !s.c.cancel(null).success());
        Appointment ghost = new Appointment(99, s.ps.findExisting(ANA).orElseThrow(), marsh, THU, NINE);
        check("unknown appointment refused", !s.c.cancel(ghost).success() && s.c.cancel(ghost).message().contains("No appointment"));
        // past appointment: book with an earlier clock, then try to cancel "now"
        Setup early = new Setup(sqlite, Clock.offset(CLOCK, Duration.ofDays(-2)));
        early.c.book(marsh, ANA, "Ana", "Lee", DOB, PH, "", LocalDate.of(2026, 12, 1), NINE); // Tue 09:00, in the past at NOW
        AppointmentService later = new AppointmentService(early.ar, CLOCK);
        boolean refused = false;
        try { later.cancelAppointment(1); } catch (BookingException e) { refused = e.getMessage().contains("already started"); }
        check("past appointment cannot be cancelled through the service", refused && early.ar.findById(1).orElseThrow().isActive());
        early.close();
        s.close();
    }

    // ---------------------------------------------------------------- helpers
    static AppointmentStatus statusOf(Setup s, int id) { return s.ar.findById(id).orElseThrow().getStatus(); }

    static boolean refused(Runnable r, String part) {
        try { r.run(); return false; } catch (IllegalStateException e) { return e.getMessage().contains(part); }
    }

    /** Wires the same objects as ClinicApp, with either storage. */
    static class Setup {
        final Database db; final PatientRepository pr; final AppointmentRepository ar; final DoctorRepository docs;
        final PatientService ps; final BookingController c;
        Setup(boolean sqlite) { this(sqlite, CLOCK); }
        Setup(boolean sqlite, Clock clock) {
            docs = new InMemoryDoctorRepository(); SampleData.loadDoctors(docs);
            db = sqlite ? Database.inMemory() : null;
            pr = sqlite ? new SqlitePatientRepository(db) : new InMemoryPatientRepository();
            ar = sqlite ? new SqliteAppointmentRepository(db, pr, docs) : new InMemoryAppointmentRepository();
            ps = new PatientService(pr, clock);
            c = new BookingController(ps, new AppointmentService(ar, clock), new DoctorService(docs),
                    sqlite ? db : Transactions.NONE);
        }
        Doctor doc(int id) { return docs.findById(id).orElseThrow(); }
        void close() { if (db != null) db.close(); }
    }
}
