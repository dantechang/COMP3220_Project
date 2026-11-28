
import clinic.model.Doctor;
import clinic.model.ClinicHours;
import clinic.repository.*;
import clinic.service.DoctorService;
import java.time.LocalDate;
import java.time.LocalTime;

// AI-assisted test code: ChatGPT.
public class DoctorCheck {

    private static int passed = 0;

    private static void check(String name, boolean result) {
        if (!result) {
            throw new AssertionError(name);
        }
        passed++;
        System.out.println("PASS: " + name);
    }

    private static boolean rejects(Runnable action) {
        try {
            action.run();
            return false;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    public static void main(String[] args) {

        DoctorRepository repo = new InMemoryDoctorRepository();
        SampleData.loadDoctors(repo);
        DoctorService service = new DoctorService(repo);

        // Doctor repository tests
        check("15 doctors loaded",
            service.getAllDoctors().size() == 15);

        check("Find doctor by ID",
            repo.findById(1).orElseThrow()
                .getFullName().equals("Sarah Marsh"));

        check("Unknown doctor ID",
            repo.findById(999).isEmpty());

        // Constructor validation tests
        check("Invalid doctor ID rejected",
            rejects(() -> new Doctor(0, "A", "B", "Cardiology")));

        check("Blank name rejected",
            rejects(() -> new Doctor(1, " ", "B", "Cardiology")));

        check("Names trimmed",
            new Doctor(99, " Sarah ", " Marsh ", " Cardiology ")
                .getFullName().equals("Sarah Marsh"));

        // Encapsulation test
        boolean protectedList = false;

        try {
            service.getAllDoctors().clear();
        } catch (UnsupportedOperationException e) {
            protectedList = true;
        }

        check("Doctor list protected",
            protectedList && repo.findAll().size() == 15);

        // Clinic scheduling tests
        check("Monday is open",
            ClinicHours.isOpenOn(LocalDate.of(2026, 11, 30)));

        check("Saturday is closed",
            !ClinicHours.isOpenOn(LocalDate.of(2026, 11, 28)));

        check("9 AM is valid",
            ClinicHours.isStandardSlot(LocalTime.of(9, 0)));

        check("9:15 AM is invalid",
            !ClinicHours.isStandardSlot(LocalTime.of(9, 15)));

        System.out.println(passed + " checks passed.");
    }
}
