package clinic.model;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * The clinic's opening rules: bookable time slots and open days.
 *
 * D2 change: in D1 the slots were hard-coded strings inside the UI and
 * any date (past, weekend) could be booked. These are business rules,
 * so they now live in the model.
 *
 * D3 change: the clinic is open 8:00 AM to 4:00 PM with 30-minute
 * appointments (16 slots per doctor per day). The slots are generated
 * from these three rules instead of being listed by hand, so changing
 * the hours or slot length only means changing one constant.
 */
public final class ClinicHours {

    public static final LocalTime OPENING_TIME = LocalTime.of(8, 0);
    public static final LocalTime CLOSING_TIME = LocalTime.of(16, 0);
    public static final Duration SLOT_LENGTH = Duration.ofMinutes(30);

    private static final List<LocalTime> STANDARD_SLOTS = generateSlots();

    private ClinicHours() {
    }

    /**
     * Builds every appointment start time from opening until the last slot
     * that still ends by closing time. 4:00 PM itself is not a start time.
     */
    private static List<LocalTime> generateSlots() {
        List<LocalTime> slots = new ArrayList<>();
        LocalTime start = OPENING_TIME;
        while (!start.plus(SLOT_LENGTH).isAfter(CLOSING_TIME)) {
            slots.add(start);
            start = start.plus(SLOT_LENGTH);
        }
        return List.copyOf(slots); // unmodifiable: callers cannot change the schedule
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
