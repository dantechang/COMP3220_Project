package clinic.repository;

import clinic.model.Appointment;
import clinic.model.AppointmentStatus;
import clinic.model.Doctor;
import clinic.model.Patient;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Stores appointments in a SQLite database so they survive restarts.
 * Only ids are stored for the patient and doctor; the objects are loaded
 * through their repositories. Rows whose patient or doctor can no longer be
 * found are skipped.
 */
public class SqliteAppointmentRepository implements AppointmentRepository {

    private final String url;
    private final DoctorRepository doctors;
    private final PatientRepository patients;
    private int nextId;

    /** @param url JDBC url, e.g. "jdbc:sqlite:clinic.db" */
    public SqliteAppointmentRepository(String url, DoctorRepository doctors, PatientRepository patients) {
        this.url = url;
        this.doctors = doctors;
        this.patients = patients;
        createTables();
        this.nextId = readMaxId() + 1;
    }

    private void createTables() {
        try (Connection c = DriverManager.getConnection(url); Statement s = c.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS appointments ("
                    + "appointment_id INTEGER PRIMARY KEY, "
                    + "patient_id INTEGER NOT NULL, "
                    + "doctor_id INTEGER NOT NULL, "
                    + "appt_date TEXT NOT NULL, "
                    + "appt_time TEXT NOT NULL, "
                    + "status TEXT NOT NULL CHECK (status IN ('BOOKED', 'CANCELLED')))");
            // A doctor cannot have two booked appointments in the same slot.
            s.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_doctor_slot "
                    + "ON appointments (doctor_id, appt_date, appt_time) WHERE status = 'BOOKED'");
        } catch (SQLException e) {
            throw dbError(e);
        }
    }

    private int readMaxId() {
        try (Connection c = DriverManager.getConnection(url);
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COALESCE(MAX(appointment_id), 0) FROM appointments")) {
            return rs.getInt(1);
        } catch (SQLException e) {
            throw dbError(e);
        }
    }

    @Override
    public int nextId() {
        return nextId++;
    }

    @Override
    public void add(Appointment appointment) {
        if (appointment == null) {
            throw new IllegalArgumentException("Appointment cannot be null");
        }
        String sql = "INSERT INTO appointments "
                + "(appointment_id, patient_id, doctor_id, appt_date, appt_time, status) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection c = DriverManager.getConnection(url); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, appointment.getAppointmentId());
            ps.setInt(2, appointment.getPatient().getPatientId());
            ps.setInt(3, appointment.getDoctor().getDoctorId());
            ps.setString(4, appointment.getDate().toString());
            ps.setString(5, appointment.getTime().toString());
            ps.setString(6, appointment.getStatus().name());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw dbError(e);
        }
    }

    @Override
    public void update(Appointment appointment) {
        if (appointment == null) {
            throw new IllegalArgumentException("Appointment cannot be null");
        }
        String sql = "UPDATE appointments SET status = ? WHERE appointment_id = ?";
        try (Connection c = DriverManager.getConnection(url); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, appointment.getStatus().name());
            ps.setInt(2, appointment.getAppointmentId());
            if (ps.executeUpdate() == 0) {
                throw new IllegalArgumentException("No stored appointment to update");
            }
        } catch (SQLException e) {
            throw dbError(e);
        }
    }

    @Override
    public Optional<Appointment> findById(int appointmentId) {
        return query("SELECT * FROM appointments WHERE appointment_id = ?", appointmentId)
                .stream().findFirst();
    }

    @Override
    public List<Appointment> findByDoctorAndDate(int doctorId, LocalDate date) {
        return query("SELECT * FROM appointments WHERE doctor_id = ? AND appt_date = ? "
                + "ORDER BY appointment_id", doctorId, date.toString());
    }

    @Override
    public List<Appointment> findByPatient(int patientId) {
        return query("SELECT * FROM appointments WHERE patient_id = ? ORDER BY appointment_id", patientId);
    }

    @Override
    public List<Appointment> findAll() {
        return query("SELECT * FROM appointments ORDER BY appointment_id");
    }

    private List<Appointment> query(String sql, Object... params) {
        List<Appointment> result = new ArrayList<>();
        try (Connection c = DriverManager.getConnection(url); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    toAppointment(rs).ifPresent(result::add);
                }
            }
        } catch (SQLException e) {
            throw dbError(e);
        }
        return result;
    }

    private Optional<Appointment> toAppointment(ResultSet rs) throws SQLException {
        Optional<Patient> patient = patients.findById(rs.getInt("patient_id"));
        Optional<Doctor> doctor = doctors.findById(rs.getInt("doctor_id"));
        if (patient.isEmpty() || doctor.isEmpty()) {
            return Optional.empty();
        }
        Appointment appointment = new Appointment(rs.getInt("appointment_id"), patient.get(), doctor.get(),
                LocalDate.parse(rs.getString("appt_date")), LocalTime.parse(rs.getString("appt_time")));
        if (AppointmentStatus.valueOf(rs.getString("status")) == AppointmentStatus.CANCELLED) {
            appointment.cancel();
        }
        return Optional.of(appointment);
    }

    private static IllegalStateException dbError(SQLException e) {
        return new IllegalStateException("Database error: " + e.getMessage(), e);
    }
}
