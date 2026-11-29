
import clinic.model.Doctor;
import clinic.model.ClinicHours;
import clinic.repository.*;
import clinic.service.DoctorService;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

// AI-assisted test code: ChatGPT, Claude.
public class DoctorCheck {

    private static int passed = 0;

    private static void check(String name, boolean result) {
        if (!result) {
            throw new AssertionError(name);
        }
        passed++;
        System.out.println("PASS: " + name);
    }

    /** True if the action throws the expected kind of exception. */
    private static boolean rejects(Class<? extends RuntimeException> expected, Runnable action) {
        try {
            action.run();
            return false;
        } catch (RuntimeException e) {
            return expected.isInstance(e);
        }
    }

    private static boolean rejects(Runnable action) {
        return rejects(IllegalArgumentException.class, action);
    }

    public static void main(String[] args) {

        DoctorRepository repo = new InMemoryDoctorRepository();
        SampleData.loadDoctors(repo);
        DoctorService service = new DoctorService(repo);

        // ----- Doctor repository tests -----
        check("All 15 sample doctors are still loaded",
            service.getAllDoctors().size() == 15);

        check("Find doctor by ID",
            repo.findById(1).orElseThrow()
                .getFullName().equals("Sarah Marsh"));

        check("Unknown doctor ID",
            repo.findById(999).isEmpty());

        long specialties = service.getAllDoctors().stream()
            .map(Doctor::getSpecialty).distinct().count();
        check("No more than 10 unique sample doctor specialties",
            specialties <= InMemoryDoctorRepository.MAX_SPECIALTIES);

        // ----- Specialty browsing tests (D3) -----
        List<String> specialtyList = service.getSpecialties();

        check("Specialties listed once each",
            specialtyList.size() == 10
            && specialtyList.stream().distinct().count() == specialtyList.size());

        check("Specialties in alphabetical order",
            specialtyList.get(0).equals("Cardiology")
            && specialtyList.get(9).equals("Psychiatry"));

        check("Cardiology has Wilson and Harris",
            service.getDoctorsBySpecialty("Cardiology").stream()
                .map(Doctor::getLastName).toList()
                .equals(List.of("Wilson", "Harris")));

        check("Specialty search ignores case and spaces",
            service.getDoctorsBySpecialty("  cardiology ").size() == 2);

        check("Unknown specialty gives empty list",
            service.getDoctorsBySpecialty("Urology").isEmpty());

        check("Blank specialty rejected",
            rejects(() -> service.getDoctorsBySpecialty(" "))
            && rejects(() -> service.getDoctorsBySpecialty(null)));

        check("Specialty lists cannot be modified",
            rejects(UnsupportedOperationException.class,
                () -> service.getSpecialties().clear())
            && rejects(UnsupportedOperationException.class,
                () -> service.getDoctorsBySpecialty("Cardiology").clear()));

        DoctorRepository mixedCase = new InMemoryDoctorRepository();
        mixedCase.add(new Doctor(1, "Ann", "One", "Cardiology"));
        mixedCase.add(new Doctor(2, "Ben", "Two", "cardiology"));
        mixedCase.add(new Doctor(3, "Cal", "Three", "CARDIOLOGY"));
        DoctorService mixedService = new DoctorService(mixedCase);

        check("Specialties differing only in case listed once",
            mixedService.getSpecialties().equals(List.of("Cardiology")));

        check("Filtering by Cardiology finds all three spellings",
            mixedService.getDoctorsBySpecialty("Cardiology").size() == 3);

        // ----- Constructor validation tests -----
        check("Invalid doctor ID rejected",
            rejects(() -> new Doctor(0, "A", "B", "Cardiology")));

        check("Blank name rejected",
            rejects(() -> new Doctor(1, " ", "B", "Cardiology")));

        check("Names trimmed",
            new Doctor(99, " Sarah ", " Marsh ", " Cardiology ")
                .getFullName().equals("Sarah Marsh"));

        // ----- Encapsulation tests -----
        boolean protectedList = false;
        try {
            service.getAllDoctors().clear();
        } catch (UnsupportedOperationException e) {
            protectedList = true;
        }
        check("Doctor list protected",
            protectedList && repo.findAll().size() == 15);

        check("Appointment slot list cannot be modified",
            rejects(UnsupportedOperationException.class,
                () -> ClinicHours.getStandardSlots().add(LocalTime.of(17, 0)))
            && ClinicHours.getStandardSlots().size() == 16);

        // ----- Repository limit tests (D3) -----
        check("Null doctor rejected",
            rejects(() -> repo.add(null)));

        check("Duplicate doctor ID rejected",
            rejects(() -> repo.add(new Doctor(1, "New", "Person", "Cardiology"))));

        check("Original doctor kept after duplicate attempt",
            repo.findById(1).orElseThrow().getFullName().equals("Sarah Marsh"));

        check("11th specialty rejected",
            rejects(IllegalStateException.class,
                () -> repo.add(new Doctor(16, "Test", "Doctor", "Urology"))));

        check("Existing specialty still accepted",
            !rejects(RuntimeException.class,
                () -> repo.add(new Doctor(16, "Test", "Doctor", "Cardiology"))));

        DoctorRepository full = new InMemoryDoctorRepository();
        for (int id = 1; id <= InMemoryDoctorRepository.MAX_DOCTORS; id++) {
            full.add(new Doctor(id, "Doc", "Number" + id, "Family Medicine"));
        }
        check("50 doctors accepted",
            full.findAll().size() == 50);

        check("51st doctor rejected",
            rejects(IllegalStateException.class,
                () -> full.add(new Doctor(51, "Doc", "Extra", "Family Medicine"))));

        // ----- Clinic scheduling tests (D3) -----
        List<LocalTime> slots = ClinicHours.getStandardSlots();

        check("Exactly 16 daily appointment slots",
            slots.size() == 16);

        check("First appointment starts at 8:00 AM",
            slots.get(0).equals(LocalTime.of(8, 0)));

        check("Last appointment starts at 3:30 PM",
            ClinicHours.getLastSlot().equals(LocalTime.of(15, 30)));

        boolean evenlySpaced = true;
        for (int i = 1; i < slots.size(); i++) {
            if (!Duration.between(slots.get(i - 1), slots.get(i)).equals(Duration.ofMinutes(30))) {
                evenlySpaced = false;
            }
        }
        check("Every consecutive slot is 30 minutes apart", evenlySpaced);

        check("8:30 AM is accepted",
            ClinicHours.isStandardSlot(LocalTime.of(8, 30)));

        check("9 AM is accepted",
            ClinicHours.isStandardSlot(LocalTime.of(9, 0)));

        check("9:15 AM is rejected",
            !ClinicHours.isStandardSlot(LocalTime.of(9, 15)));

        check("7:30 AM is rejected",
            !ClinicHours.isStandardSlot(LocalTime.of(7, 30)));

        check("4:00 PM is rejected",
            !ClinicHours.isStandardSlot(LocalTime.of(16, 0)));

        check("Monday is open",
            ClinicHours.isOpenOn(LocalDate.of(2026, 11, 30)));

        check("Saturday and Sunday bookings are rejected",
            !ClinicHours.isOpenOn(LocalDate.of(2026, 11, 28))
            && !ClinicHours.isOpenOn(LocalDate.of(2026, 11, 29)));

        System.out.println(passed + " checks passed.");
    }
}
