package clinic;

import clinic.repository.*;
import clinic.service.*;
import clinic.ui.*;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.stage.Stage;

import java.nio.file.Path;
import java.time.Clock;

public class ClinicApp extends Application {
    private Database database;
    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        database = new Database(Path.of("data", "clinic.db"));
        Clock clock = Clock.systemDefaultZone();
        var doctors = new InMemoryDoctorRepository();
        SampleData.loadDoctors(doctors);
        var patients = new SqlitePatientRepository(database);
        var appointments = new SqliteAppointmentRepository(database, patients, doctors);
        var controller = new BookingController(new PatientService(patients, clock),
                new AppointmentService(appointments, clock), new DoctorService(doctors), database);

        var screen = new ScrollPane(new BookingView(controller).build());
        screen.setFitToWidth(true);
        // The screen is used by the clinic's receptionist, who books and cancels for patients
        stage.setTitle("Clinic Booking - Reception");
        stage.setScene(new Scene(screen, 540, 720));
        stage.show();
    }

    @Override
    public void stop() {
        if (database != null) {
            database.close();
        }
    }
}
