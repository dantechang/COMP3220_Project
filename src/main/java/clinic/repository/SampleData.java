package clinic.repository;

import clinic.model.Doctor;

/**
 * Loads the clinic's 15 sample doctors.
 * D2 change: in D1 this list was built inside UI.start().
 */
public final class SampleData {

    private SampleData() {
    }

    public static void loadDoctors(DoctorRepository doctors) {
        doctors.add(new Doctor(1, "Sarah", "Marsh", "Internal Medicine"));
        doctors.add(new Doctor(2, "James", "Wilson", "Cardiology"));
        doctors.add(new Doctor(3, "Emily", "Chen", "Dermatology"));
        doctors.add(new Doctor(4, "Michael", "Patel", "Pediatrics"));
        doctors.add(new Doctor(5, "Olivia", "Brown", "Neurology"));
        doctors.add(new Doctor(6, "Daniel", "Kim", "Orthopedics"));
        doctors.add(new Doctor(7, "Sophia", "Martinez", "Family Medicine"));
        doctors.add(new Doctor(8, "Ethan", "Taylor", "Psychiatry"));
        doctors.add(new Doctor(9, "Ava", "Anderson", "Obstetrics and Gynecology"));
        doctors.add(new Doctor(10, "Noah", "Thomas", "Ophthalmology"));
        doctors.add(new Doctor(11, "Mia", "Jackson", "Endocrinology"));
        doctors.add(new Doctor(12, "Liam", "White", "Gastroenterology"));
        doctors.add(new Doctor(13, "Isabella", "Harris", "Pulmonology"));
        doctors.add(new Doctor(14, "Lucas", "Martin", "Urology"));
        doctors.add(new Doctor(15, "Charlotte", "Thompson", "Rheumatology"));
    }
}
