package clinic.model;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * The clinic's opening rules: bookable time slots and open days.
 *
 * D2 change: in D1 the slots were hard-coded strings inside the UI and
 * any date (past, weekend) could be booked. These are business rules,
 * so they now live in the model.
 */
public final class ClinicHours {

    private static final List<LocalTime> STANDARD_SLOTS = List.of(
            LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(11, 0),
            LocalTime.of(13, 0), LocalTime.of(14, 0), LocalTime.of(15, 0));

    private ClinicHours() {
    }

    /** Unmodifiable list of the daily appointment start times. */
    public static List<LocalTime> getStandardSlots() {
        return STANDARD_SLOTS;
    }

    /** Start time of the last appointment of the day. */
    public static LocalTime getLastSlot() {
        return STANDARD_SLOTS.get(STANDARD_SLOTS.size() - 1);
    }

    public static boolean isStandardSlot(LocalTime time) {
        return STANDARD_SLOTS.contains(time);
    }

    /** The clinic is open Monday to Friday. */
    public static boolean isOpenOn(LocalDate date) {
        DayOfWeek day = date.getDayOfWeek();
        return day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY;
    }
}
