import clinic.model.*;
import clinic.repository.*;
import clinic.service.*;
import clinic.ui.BookingController;

import java.lang.reflect.Method;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * D3: the app never loads a whole table. The reception list reads one day at a time,
 * the cancelled filter runs in the query, and the patient conflict check reads one day.
 */
public class ScopedQueryCheck {
    static int fails = 0;
    static void check(String name, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + name); if (!ok) fails++; }

    static final Clock CLOCK = Clock.fixed(LocalDateTime.of(2026, 12, 2, 7, 0).atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
    static final LocalDate DOB = LocalDate.of(1990, 1, 1);

    public static void main(String[] a) throws Exception {
        // ---- 1. No "load everything" methods exist any more
        for (Class<?> repo : List.of(AppointmentRepository.class, PatientRepository.class)) {
            List<String> loadAll = Arrays.stream(repo.getMethods())
                    .filter(m -> m.getParameterCount() == 0 && List.class.isAssignableFrom(m.getReturnType()))
                    .map(Method::getName).toList();
            check(repo.getSimpleName() + " has no method that returns every row " + loadAll, loadAll.isEmpty());
        }
        check("AppointmentService has no getAllAppointments/getActiveAppointments",
              Arrays.stream(AppointmentService.class.getMethods()).noneMatch(m -> m.getName().equals("getAllAppointments") || m.getName().equals("getActiveAppointments")));
        check("PatientService has no getAllPatients",
              Arrays.stream(PatientService.class.getMethods()).noneMatch(m -> m.getName().equals("getAllPatients")));

        // ---- 2. Same data in memory and in SQLite: 20 weekdays x 3 doctors x several slots
        DoctorRepository docs = new InMemoryDoctorRepository(); SampleData.loadDoctors(docs);
        Doctor d1 = docs.findAll().get(0), d2 = docs.findAll().get(1), d3 = docs.findAll().get(2);
        try (Database db = Database.inMemory()) {
            Setup mem = new Setup(new InMemoryPatientRepository(), null, docs, null);
            SqlitePatientRepository spr = new SqlitePatientRepository(db);
            Setup sql = new Setup(spr, new SqliteAppointmentRepository(db, spr, docs), docs, db);
            List<LocalDate> days = new ArrayList<>();
            for (LocalDate d = LocalDate.of(2026, 12, 3); days.size() < 20; d = d.plusDays(1))
                if (ClinicHours.isOpenOn(d)) days.add(d);
            List<LocalTime> slots = ClinicHours.getStandardSlots();
            int booked = 0;
            for (Setup s : List.of(mem, sql)) {
                int n = 0;
                for (LocalDate day : days)
                    for (Doctor doc : List.of(d1, d2, d3))
                        for (int i = 0; i < 4; i++) {
                            n++;
                            String card = card(n);
                            Patient p = s.ps.registerPatient(card, "Pat", name(n), DOB, "519-555-0100", "");
                            Appointment ap = s.as.bookAppointment(p, doc, day, slots.get(i * 2 + (doc == d2 ? 1 : 0)));
                            if (n % 5 == 0) s.as.cancelAppointment(ap.getAppointmentId());
                        }
                booked = n;
            }
            check("setup: " + booked + " appointments over " + days.size() + " days in each storage", booked == 240);
            LocalDate day = days.get(7);
            for (Setup s : List.of(mem, sql)) {
                String tag = s.db == null ? "[memory] " : "[SQLite] ";
                List<Appointment> all = s.as.getAppointmentsForDay(day, null, true);
                List<Appointment> active = s.as.getAppointmentsForDay(day, null, false);
                List<Appointment> one = s.as.getAppointmentsForDay(day, d2, true);
                check(tag + "day list has only that day (12 of 240)", all.size() == 12 && all.stream().allMatch(x -> x.getDate().equals(day)));
                check(tag + "cancelled filtered out by the query", active.stream().allMatch(Appointment::isActive)
                      && active.size() == all.stream().filter(Appointment::isActive).count() && active.size() < all.size());
                check(tag + "doctor filter", one.size() == 4 && one.stream().allMatch(x -> x.getDoctor().getDoctorId() == d2.getDoctorId()));
                boolean ordered = true;
                for (int i = 1; i < all.size(); i++) ordered &= !all.get(i).getTime().isBefore(all.get(i - 1).getTime());
                check(tag + "ordered by time", ordered);
                check(tag + "no date chosen -> empty, nothing loaded", s.as.getAppointmentsForDay(null, null, true).isEmpty());
                check(tag + "day with no bookings -> empty", s.as.getAppointmentsForDay(LocalDate.of(2027, 6, 1), null, true).isEmpty());
                check(tag + "patients counted, not loaded", s.ps.countPatients() == 240);
                boolean ro = false;
                try { all.clear(); } catch (UnsupportedOperationException e) { ro = true; }
                check(tag + "day list is read-only", ro);
            }
            check("memory and SQLite return the same day list",
                  ids(mem.as.getAppointmentsForDay(day, null, true)).equals(ids(sql.as.getAppointmentsForDay(day, null, true))));

            // ---- 3. SQLite uses the indexes (no full-table scan)
            String dayPlan = plan(db, "SELECT * FROM appointments WHERE appt_date = '2026-12-14' AND status = 'BOOKED' ORDER BY appt_date, appt_time, appointment_id");
            String patientPlan = plan(db, "SELECT * FROM appointments WHERE patient_id = 5 AND appt_date = '2026-12-14'");
            System.out.println("  day query plan:     " + dayPlan);
            System.out.println("  patient query plan: " + patientPlan);
            check("day query uses the appointments_by_day index", dayPlan.contains("appointments_by_day") && !dayPlan.contains("SCAN appointments"));
            check("patient check uses the appointments_by_patient index", patientPlan.contains("appointments_by_patient") && !patientPlan.contains("SCAN appointments"));

            // ---- 4. Through the controller the receptionist sees one day
            BookingController c = new BookingController(sql.ps, sql.as, new DoctorService(docs), db);
            check("controller: one day, all doctors", c.getAppointments(day, null, false).stream().allMatch(x -> x.getDate().equals(day)));
            check("controller: one day, one doctor", c.getAppointments(day, d1, true).size() == 4);
        }
        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
    }

    static List<Integer> ids(List<Appointment> l) { return l.stream().map(Appointment::getAppointmentId).toList(); }

    static String plan(Database db, String sql) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (Statement st = db.connection().createStatement(); ResultSet rs = st.executeQuery("EXPLAIN QUERY PLAN " + sql)) {
            while (rs.next()) sb.append(rs.getString("detail")).append("; ");
        }
        return sb.toString();
    }

    static String name(int n) { String s = ""; do { s += (char) ('a' + n % 26); n /= 26; } while (n > 0); return "X" + s; }

    /** A valid health card (Luhn check digit) for test patient n. */
    static String card(int n) {
        String base = String.format("%09d", 100000000 + n);
        for (int d = 0; d <= 9; d++) {
            String full = base + d; int sum = 0;
            for (int i = 0; i < 10; i++) { int x = full.charAt(9 - i) - '0'; if (i % 2 == 1) { x *= 2; if (x > 9) x -= 9; } sum += x; }
            if (sum % 10 == 0) return full;
        }
        throw new IllegalStateException();
    }

    static class Setup {
        final PatientService ps; final AppointmentService as; final Database db;
        Setup(PatientRepository pr, AppointmentRepository ar, DoctorRepository docs, Database db) {
            this.db = db;
            ps = new PatientService(pr, CLOCK);
            as = new AppointmentService(ar == null ? new InMemoryAppointmentRepository() : ar, CLOCK);
        }
    }
}
