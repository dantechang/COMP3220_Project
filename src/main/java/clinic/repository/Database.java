package clinic.repository;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.function.Supplier;

/**
 * Technical component that owns the SQLite connection and creates the schema.
 *
 * D3: the clinic's data now survives closing the app. SQLite was chosen because
 * it is a single local file with no server to install, which fits a desktop
 * JavaFX app used at one front desk.
 */
public class Database implements Transactions, AutoCloseable {

    private final Connection connection;

    /** Opens (or creates) the database file and makes sure the tables exist. */
    public Database(Path file) {
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        } catch (Exception e) {
            throw new DataAccessException("Could not open the clinic database at " + file, e);
        }
        initialise("Could not set up the clinic database at " + file);
    }

    /** In-memory database, used by the tests. Nothing is written to disk. */
    public static Database inMemory() {
        return new Database();
    }

    private Database() {
        try {
            connection = DriverManager.getConnection("jdbc:sqlite::memory:");
        } catch (SQLException e) {
            throw new DataAccessException("Could not create the in-memory database", e);
        }
        initialise("Could not set up the in-memory database");
    }

    /** Default location: a "ClinicBooking" folder in the user's home folder. */
    public static Path defaultFile() {
        return Path.of(System.getProperty("user.home"), "ClinicBooking", "clinic.db");
    }

    public Connection connection() {
        return connection;
    }

    /** Creates the tables; closes the connection again if that fails, so it does not leak. */
    private void initialise(String errorMessage) {
        try {
            createSchema();
        } catch (SQLException e) {
            try {
                connection.close();
            } catch (SQLException ignored) {
                // already failing; the original error is the useful one
            }
            throw new DataAccessException(errorMessage, e);
        }
    }

    @Override
    public <T> T run(Supplier<T> work) {
        try {
            connection.setAutoCommit(false);
        } catch (SQLException e) {
            throw new DataAccessException("Could not start a database transaction", e);
        }
        try {
            T result = work.get();
            connection.commit();
            return result;
        } catch (RuntimeException e) {
            rollback();
            throw e;
        } catch (SQLException e) {
            rollback();
            throw new DataAccessException("Could not save the changes", e);
        } finally {
            try {
                connection.setAutoCommit(true);
            } catch (SQLException ignored) {
                // the connection is unusable anyway; the next call will report it
            }
        }
    }

    private void rollback() {
        try {
            connection.rollback();
        } catch (SQLException ignored) {
            // the original error is the useful one
        }
    }

    private void createSchema() throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS patients (
                        patient_id     INTEGER PRIMARY KEY,
                        health_number  TEXT    NOT NULL UNIQUE CHECK (length(health_number) = 10),
                        version_code   TEXT    NOT NULL DEFAULT '',
                        first_name     TEXT    NOT NULL,
                        last_name      TEXT    NOT NULL,
                        date_of_birth  TEXT    NOT NULL,
                        phone          TEXT    NOT NULL,
                        email          TEXT    NOT NULL DEFAULT ''
                    )""");
            // Doctors come from SampleData (not stored), so doctor_id has no foreign key.
            st.execute("""
                    CREATE TABLE IF NOT EXISTS appointments (
                        appointment_id INTEGER PRIMARY KEY,
                        patient_id     INTEGER NOT NULL REFERENCES patients(patient_id),
                        doctor_id      INTEGER NOT NULL,
                        appt_date      TEXT    NOT NULL,
                        appt_time      TEXT    NOT NULL,
                        status         TEXT    NOT NULL CHECK (status IN ('BOOKED', 'CANCELLED'))
                    )""");
            // Last line of defence against double-booking: at most one BOOKED appointment
            // per doctor per slot, and per patient per slot. Cancelled ones do not count.
            st.execute("""
                    CREATE UNIQUE INDEX IF NOT EXISTS one_booking_per_doctor_slot
                    ON appointments (doctor_id, appt_date, appt_time) WHERE status = 'BOOKED'""");
            // Indexes for the day / patient queries, so SQLite finds the rows without a full scan
            st.execute("CREATE INDEX IF NOT EXISTS appointments_by_day ON appointments (appt_date, doctor_id)");
            st.execute("CREATE INDEX IF NOT EXISTS appointments_by_patient ON appointments (patient_id, appt_date)");
            st.execute("""
                    CREATE UNIQUE INDEX IF NOT EXISTS one_booking_per_patient_slot
                    ON appointments (patient_id, appt_date, appt_time) WHERE status = 'BOOKED'""");
        }
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw new DataAccessException("Could not close the clinic database", e);
        }
    }
}
