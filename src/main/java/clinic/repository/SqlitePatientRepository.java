package clinic.repository;

import clinic.model.Patient;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Stores patients in the SQLite "patients" table.
 *
 * D3: same interface as InMemoryPatientRepository, so PatientService did not
 * change when storage moved to a database (DIP / Repository pattern).
 * All queries use PreparedStatement parameters, so typed text cannot change the SQL.
 */
public class SqlitePatientRepository implements PatientRepository {

    private static final String COLUMNS =
            "patient_id, health_number, version_code, first_name, last_name, date_of_birth, phone, email";

    private final Connection db;
    private int nextId;

    public SqlitePatientRepository(Database database) {
        this.db = database.connection();
        this.nextId = queryMaxId() + 1;
    }

    @Override
    public int nextId() {
        return nextId++;
    }

    @Override
    public void add(Patient p) {
        if (p == null) {
            throw new IllegalArgumentException("Patient cannot be null");
        }
        if (findById(p.getPatientId()).isPresent()) {
            throw new IllegalArgumentException("A patient with ID " + p.getPatientId() + " already exists");
        }
        if (findByHealthNumber(p.getHealthNumber()).isPresent()) {
            throw new IllegalArgumentException("Health card " + p.getHealthCardDisplay() + " is already registered");
        }
        String sql = "INSERT INTO patients (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement st = db.prepareStatement(sql)) {
            st.setInt(1, p.getPatientId());
            st.setString(2, p.getHealthNumber());
            st.setString(3, p.getVersionCode());
            st.setString(4, p.getFirstName());
            st.setString(5, p.getLastName());
            st.setString(6, p.getDateOfBirth().toString());
            st.setString(7, p.getPhone());
            st.setString(8, p.getEmail());
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("Could not save patient " + p.getPatientId(), e);
        }
        nextId = Math.max(nextId, p.getPatientId() + 1);
    }

    @Override
    public void update(Patient p) {
        String sql = "UPDATE patients SET version_code = ?, phone = ?, email = ? WHERE patient_id = ?";
        try (PreparedStatement st = db.prepareStatement(sql)) {
            st.setString(1, p.getVersionCode());
            st.setString(2, p.getPhone());
            st.setString(3, p.getEmail());
            st.setInt(4, p.getPatientId());
            if (st.executeUpdate() == 0) {
                throw new IllegalArgumentException("Cannot update a patient that is not stored");
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not update patient " + p.getPatientId(), e);
        }
    }

    @Override
    public Optional<Patient> findById(int patientId) {
        return queryOne("SELECT " + COLUMNS + " FROM patients WHERE patient_id = ?", patientId);
    }

    @Override
    public Optional<Patient> findByHealthNumber(String healthNumber) {
        return queryOne("SELECT " + COLUMNS + " FROM patients WHERE health_number = ?", healthNumber);
    }

    @Override
    public List<Patient> findAll() {
        List<Patient> result = new ArrayList<>();
        try (Statement st = db.createStatement();
             ResultSet rs = st.executeQuery("SELECT " + COLUMNS + " FROM patients ORDER BY patient_id")) {
            while (rs.next()) {
                result.add(toPatient(rs));
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not load patients", e);
        }
        return List.copyOf(result);
    }

    private Optional<Patient> queryOne(String sql, Object key) {
        try (PreparedStatement st = db.prepareStatement(sql)) {
            st.setObject(1, key);
            try (ResultSet rs = st.executeQuery()) {
                return rs.next() ? Optional.of(toPatient(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not look up patient", e);
        }
    }

    /**
     * Rebuilds a Patient from a row; the constructor re-validates the stored data.
     * A row that is no longer valid is reported as a DataAccessException, not a crash.
     */
    private static Patient toPatient(ResultSet rs) throws SQLException {
        int id = rs.getInt("patient_id");
        try {
            String card = rs.getString("health_number") + rs.getString("version_code");
            return new Patient(id, card,
                    rs.getString("first_name"), rs.getString("last_name"),
                    LocalDate.parse(rs.getString("date_of_birth")),
                    rs.getString("phone"), rs.getString("email"));
        } catch (RuntimeException e) {
            throw new DataAccessException("Stored data for patient " + id + " is not valid: " + e.getMessage(), e);
        }
    }

    private int queryMaxId() {
        try (Statement st = db.createStatement();
             ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(patient_id), 0) FROM patients")) {
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new DataAccessException("Could not read patient IDs", e);
        }
    }
}
