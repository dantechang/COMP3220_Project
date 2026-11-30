package clinic.repository;

import clinic.model.Appointment;
import clinic.model.AppointmentStatus;
import clinic.model.Doctor;
import clinic.model.Patient;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Stores appointments in the SQLite "appointments" table.
 *
 * D3: queries are always limited to one day, doctor or patient; the table is never
 * loaded as a whole. Same interface as InMemoryAppointmentRepository, so AppointmentService only
 * needed one change (saving a cancellation with update()). A row stores the patient
 * and doctor IDs; the full Patient and Doctor objects are looked up through their
 * own repositories when the row is loaded.
 */
public class SqliteAppointmentRepository implements AppointmentRepository {

    private static final String COLUMNS =
            "appointment_id, patient_id, doctor_id, appt_date, appt_time, status";

    private final Connection db;
    private final PatientRepository patients;
    private final DoctorRepository doctors;
    private int nextId;

    public SqliteAppointmentRepository(Database database, PatientRepository patients,
                                       DoctorRepository doctors) {
        this.db = database.connection();
        this.patients = patients;
        this.doctors = doctors;
        this.nextId = queryMaxId() + 1;
    }

    @Override
    public int nextId() {
        return nextId++;
    }

    @Override
    public void add(Appointment a) {
        if (a == null) {
            throw new IllegalArgumentException("Appointment cannot be null");
        }
        if (findById(a.getAppointmentId()).isPresent()) {
            throw new IllegalArgumentException("An appointment with ID " + a.getAppointmentId() + " already exists");
        }
        String sql = "INSERT INTO appointments (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement st = db.prepareStatement(sql)) {
            st.setInt(1, a.getAppointmentId());
            st.setInt(2, a.getPatient().getPatientId());
            st.setInt(3, a.getDoctor().getDoctorId());
            st.setString(4, a.getDate().toString());
            st.setString(5, a.getTime().toString());
            st.setString(6, a.getStatus().name());
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException(isConstraint(e)
                    ? "That slot is already taken (database check)"
                    : "Could not save appointment " + a.getAppointmentId(), e);
        }
        nextId = Math.max(nextId, a.getAppointmentId() + 1);
    }

    @Override
    public void update(Appointment a) {
        try (PreparedStatement st = db.prepareStatement(
                "UPDATE appointments SET status = ? WHERE appointment_id = ?")) {
            st.setString(1, a.getStatus().name());
            st.setInt(2, a.getAppointmentId());
            if (st.executeUpdate() == 0) {
                throw new IllegalArgumentException("Cannot update an appointment that is not stored");
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not update appointment " + a.getAppointmentId(), e);
        }
    }

    @Override
    public Optional<Appointment> findById(int appointmentId) {
        List<Appointment> found = query("WHERE appointment_id = ?", appointmentId);
        return found.isEmpty() ? Optional.empty() : Optional.of(found.get(0));
    }

    @Override
    public List<Appointment> findByDoctorAndDate(int doctorId, LocalDate date) {
        return query("WHERE doctor_id = ? AND appt_date = ?", doctorId, date.toString());
    }

    @Override
    public List<Appointment> findByPatientAndDate(int patientId, LocalDate date) {
        return query("WHERE patient_id = ? AND appt_date = ?", patientId, date.toString());
    }

    /** Only the requested day (and doctor / status) is read from the database. */
    @Override
    public List<Appointment> findForDay(LocalDate date, Integer doctorId, boolean includeCancelled) {
        StringBuilder where = new StringBuilder("WHERE appt_date = ?");
        List<Object> params = new ArrayList<>(List.of(date.toString()));
        if (doctorId != null) {
            where.append(" AND doctor_id = ?");
            params.add(doctorId);
        }
        if (!includeCancelled) {
            where.append(" AND status = 'BOOKED'");
        }
        return query(where.toString(), params.toArray());
    }

    /**
     * Runs SELECT ... with the given WHERE clause and parameters, ordered by time.
     * Every caller passes a WHERE clause: there is deliberately no "load everything" query.
     */
    private List<Appointment> query(String where, Object... params) {
        String sql = "SELECT " + COLUMNS + " FROM appointments " + where
                + " ORDER BY appt_date, appt_time, appointment_id";
        List<Appointment> result = new ArrayList<>();
        Map<Integer, Patient> patientCache = new HashMap<>(); // one lookup per patient, not per row
        try (PreparedStatement st = db.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                st.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()) {
                    result.add(toAppointment(rs, patientCache));
                }
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not load appointments", e);
        }
        return List.copyOf(result);
    }

    private Appointment toAppointment(ResultSet rs, Map<Integer, Patient> patientCache) throws SQLException {
        int id = rs.getInt("appointment_id");
        int patientId = rs.getInt("patient_id");
        int doctorId = rs.getInt("doctor_id");
        Patient patient = patientCache.computeIfAbsent(patientId, pid -> patients.findById(pid)
                .orElseThrow(() -> new DataAccessException(
                        "Appointment " + id + " refers to unknown patient " + pid, null)));
        Doctor doctor = doctors.findById(doctorId)
                .orElseThrow(() -> new DataAccessException(
                        "Appointment " + id + " refers to unknown doctor " + doctorId, null));
        try {
            return new Appointment(id, patient, doctor,
                    LocalDate.parse(rs.getString("appt_date")),
                    LocalTime.parse(rs.getString("appt_time")),
                    AppointmentStatus.valueOf(rs.getString("status")));
        } catch (RuntimeException e) {
            throw new DataAccessException("Stored data for appointment " + id + " is not valid: " + e.getMessage(), e);
        }
    }

    private static boolean isConstraint(SQLException e) {
        return e.getMessage() != null && e.getMessage().contains("CONSTRAINT");
    }

    private int queryMaxId() {
        try (Statement st = db.createStatement();
             ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(appointment_id), 0) FROM appointments")) {
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new DataAccessException("Could not read appointment IDs", e);
        }
    }
}
