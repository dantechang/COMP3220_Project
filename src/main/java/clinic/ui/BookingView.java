package clinic.ui;

import clinic.model.Appointment;
import clinic.model.Doctor;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Predicate;

/**
 * The clinic receptionist's booking screen. Only builds controls and forwards user actions
 * to the controller (D2 change: no data or business logic here).
 * D3: it is a staff screen, not a patient self-service screen, so staff can book and cancel
 * for any patient; the cancel dialog shows whose appointment it is. The appointment list
 * shows one day at a time, loaded from the database by date.
 */
public class BookingView {

    private static final String ERROR_STYLE = "-fx-text-fill: #b00020;";
    private static final String OK_STYLE = "-fx-text-fill: #1b6e2a;";

    /** Dates are always shown and typed as YYYY-MM-DD, whatever the computer's region. */
    private static final StringConverter<LocalDate> ISO_DATES = new StringConverter<>() {
        @Override
        public String toString(LocalDate d) {
            return d == null ? "" : d.format(DateTimeFormatter.ISO_LOCAL_DATE);
        }

        @Override
        public LocalDate fromString(String text) {
            return text == null || text.isBlank() ? null
                    : LocalDate.parse(text.trim(), DateTimeFormatter.ISO_LOCAL_DATE);
        }
    };

    private final BookingController controller;

    private final TextField healthCard = new TextField();
    private final ListView<Doctor> docList = new ListView<>();
    private final TextField first = new TextField();
    private final TextField last = new TextField();
    private final DatePicker dob = new DatePicker();
    private final TextField phone = new TextField();
    private final TextField email = new TextField();
    private final DatePicker date = new DatePicker();
    private final ComboBox<LocalTime> time = new ComboBox<>();
    private final Label timeHint = new Label();
    private final Label msg = new Label();
    private final ListView<Appointment> apptList = new ListView<>();
    private final CheckBox showCancelled = new CheckBox("Show cancelled");
    private final Label apptHeading = new Label();

    public BookingView(BookingController controller) {
        this.controller = controller;
    }

    public Parent build() {
        ComboBox<String> specialty = new ComboBox<>();
        specialty.getItems().add("All specialties");
        specialty.getItems().addAll(controller.getSpecialties());
        specialty.getSelectionModel().selectFirst();
        docList.getItems().setAll(controller.getDoctors());
        specialty.setOnAction(event -> {
            docList.getSelectionModel().clearSelection();
            docList.getItems().setAll(specialty.getSelectionModel().getSelectedIndex() == 0
                    ? controller.getDoctors() : controller.getDoctorsBySpecialty(specialty.getValue()));
            refreshTimes();
        });
        healthCard.setPromptText("10 digits, optional 2-letter version");
        docList.setPrefHeight(150);
        docList.setMinHeight(150);

        first.setPromptText("e.g. Ana");
        last.setPromptText("e.g. Lee");
        phone.setPromptText("e.g. 519-555-0100");
        email.setPromptText("optional, e.g. ana@example.com");

        dob.setConverter(ISO_DATES);
        date.setConverter(ISO_DATES);

        // Date of birth: only days before today can be picked
        dob.setPromptText("YYYY-MM-DD");
        dob.setDayCellFactory(p -> limitDays(d -> d.isBefore(LocalDate.now())));

        // Appointment date: past days and weekends are greyed out
        date.setDayCellFactory(p -> limitDays(controller::isBookableDate));
        date.setValue(nextBookableDate());

        setUpTimeBox();
        // The time list and the day's appointment list follow the chosen doctor and date
        docList.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> refresh());
        date.valueProperty().addListener((obs, o, n) -> refresh());
        refreshTimes();

        timeHint.setWrapText(true);
        timeHint.setStyle("-fx-font-size: 11px; -fx-text-fill: #555555;");
        msg.setMinHeight(Region.USE_PREF_SIZE);
        msg.setWrapText(true);

        apptList.setPrefHeight(180);
        apptList.setPlaceholder(new Label("No appointments on this day"));
        apptList.setCellFactory(p -> new ListCell<>() {
            @Override
            protected void updateItem(Appointment a, boolean empty) {
                super.updateItem(a, empty);
                setText(empty || a == null ? null : a.toString());
                setStyle(a != null && !a.isActive() ? "-fx-text-fill: #888888;" : "");
            }
        });

        Button bookBtn = new Button("Book Appointment");
        bookBtn.setDefaultButton(true);
        bookBtn.setOnAction(e -> onBook());
        Button cancelBtn = new Button("Cancel Selected Appointment");
        cancelBtn.setOnAction(e -> onCancel());
        // Cancelled appointments stay on record but are hidden unless asked for
        showCancelled.setOnAction(e -> refreshAppointmentList());

        GridPane details = new GridPane();
        details.setHgap(10);
        details.setVgap(6);
        ColumnConstraints labels = new ColumnConstraints(145);
        ColumnConstraints fields = new ColumnConstraints();
        fields.setHgrow(Priority.ALWAYS);
        details.getColumnConstraints().addAll(labels, fields);
        details.addRow(0, new Label("Health card number *"), healthCard);
        details.addRow(1, new Label("First name *"), first);
        details.addRow(2, new Label("Last name *"), last);
        details.addRow(3, new Label("Date of birth *"), dob);
        details.addRow(4, new Label("Phone *"), phone);
        details.addRow(5, new Label("Email"), email);
        details.addRow(6, new Label("Date *"), date);
        details.addRow(7, new Label("Time *"), time);
        details.add(timeHint, 1, 8);

        VBox root = new VBox(8,
                new Label("Specialty"), specialty,
                new Label("Choose a doctor:"), docList,
                new Label("Patient details and appointment:"), details,
                bookBtn, msg,
                new HBox(20, apptHeading, showCancelled), apptList,
                cancelBtn);
        root.setPadding(new Insets(15));
        refresh();
        return root;
    }

    private void setUpTimeBox() {
        time.setPrefWidth(150);
        // Keep showing the prompt when nothing is selected
        // (JavaFX otherwise shows a blank box after the value is cleared).
        time.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(LocalTime t, boolean empty) {
                super.updateItem(t, empty);
                setText(empty || t == null ? time.getPromptText() : t.toString());
            }
        });
        time.setPlaceholder(new Label("No free times"));
    }

    private void onBook() {
        if (!commitTypedDate(dob, "date of birth") || !commitTypedDate(date, "appointment date")) {
            return;
        }
        BookingResult result = controller.book(
                docList.getSelectionModel().getSelectedItem(),
                healthCard.getText(), first.getText(), last.getText(), dob.getValue(),
                phone.getText(), email.getText(),
                date.getValue(), time.getValue());

	        LocalTime selectedTime = time.getValue();
        show(result);
        refresh();

               if (!result.success() && selectedTime != null && 			time.getItems().contains(selectedTime)) {
                time.setValue(selectedTime);
        }

    }

    private void onCancel() {
        Appointment selected = apptList.getSelectionModel().getSelectedItem();
        if (selected == null) {
            show(BookingResult.error("Select an appointment to cancel."));
            return;
        }

        ButtonType keep = new ButtonType("Keep appointment", ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType cancel = new ButtonType("Confirm cancellation", ButtonBar.ButtonData.OTHER);

        Alert dialog = new Alert(Alert.AlertType.CONFIRMATION, "", keep, cancel);
        dialog.initOwner(apptList.getScene().getWindow());
        dialog.setTitle("Cancel appointment");
        // Reception screen: show whose appointment it is, so staff confirm with the patient first
        dialog.setHeaderText("Cancel this appointment for " + selected.getPatient().getFullName() + "?");
        dialog.setContentText("Health card: " + selected.getPatient().getHealthCardDisplay()
                + "\n" + selected.getDoctor() + " on " + selected.getDate() + " at " + selected.getTime()
                + "\n\nConfirm the patient's identity before cancelling.");

        Button keepButton = (Button) dialog.getDialogPane().lookupButton(keep);
        keepButton.setDefaultButton(true);

        if (dialog.showAndWait().orElse(keep) == cancel) {
            show(controller.cancel(selected));
            refresh();
        }
    }

    private void show(BookingResult result) {
        msg.setText(result.message());
        msg.setStyle(result.success() ? OK_STYLE : ERROR_STYLE);
    }

    /**
     * Loads only the selected day's appointments (and only the selected doctor's, if one is
     * chosen), never the whole appointment history.
     */
    private void refreshAppointmentList() {
        LocalDate day = date.getValue();
        Doctor doctor = docList.getSelectionModel().getSelectedItem();
        apptHeading.setText(day == null ? "Appointments:"
                : "Appointments on " + day + (doctor == null ? " (all doctors):" : " for Dr. " + doctor.getLastName() + ":"));
        apptList.getItems().setAll(controller.getAppointments(day, doctor, showCancelled.isSelected()));
    }

    private void refresh() {
        refreshAppointmentList();
        refreshTimes();
    }

    /** Offers only free slots for the chosen doctor and day, and says why when there are none. */
    private void refreshTimes() {
        Doctor doctor = docList.getSelectionModel().getSelectedItem();
        LocalDate day = date.getValue();
        List<LocalTime> free = controller.getAvailableTimes(doctor, day);

        time.getSelectionModel().clearSelection();
        time.setValue(null);
        time.getItems().setAll(free);

        if (doctor == null) {
            time.setPromptText("Select a doctor");
            timeHint.setText("Choose a doctor above to see free times.");
        } else if (day == null || !controller.isBookableDate(day)) {
            time.setPromptText("No times");
            timeHint.setText(day != null && day.equals(LocalDate.now())
                    ? "No more appointments today. Choose another day."
                    : "The clinic only books weekdays from today onward.");
        } else if (free.isEmpty()) {
            time.setPromptText("Fully booked");
            timeHint.setText("No free times left on this day. Try another day.");
        } else {
            time.setPromptText("Choose a time");
            timeHint.setText(free.size() + (free.size() == 1 ? " free time" : " free times") + " on this day.");
        }
        // Make the button cell repaint with the new prompt text
        time.setButtonCell(time.getButtonCell());
        time.getButtonCell().setText(time.getPromptText());
    }

    /**
     * A DatePicker only keeps typed text after Enter or leaving the field.
     * This makes sure typed dates are used, and reports text that is not a date.
     */
    private boolean commitTypedDate(DatePicker picker, String label) {
        String text = picker.getEditor().getText();
        if (text == null || text.isBlank()) {
            picker.setValue(null);
            return true;
        }
        try {
            picker.setValue(picker.getConverter().fromString(text.trim()));
            return true;
        } catch (RuntimeException ex) {
            show(BookingResult.error("The " + label + " \"" + text.trim()
                    + "\" is not a valid date. Use the calendar or type YYYY-MM-DD."));
            return false;
        }
    }

    private LocalDate nextBookableDate() {
        LocalDate d = LocalDate.now();
        while (!controller.isBookableDate(d)) {
            d = d.plusDays(1);
        }
        return d;
    }

    private static DateCell limitDays(Predicate<LocalDate> allowed) {
        return new DateCell() {
            @Override
            public void updateItem(LocalDate item, boolean empty) {
                super.updateItem(item, empty);
                boolean disabled = empty || item == null || !allowed.test(item);
                setDisable(disabled);
                if (disabled && !empty) {
                    setStyle("-fx-background-color: #eeeeee;");
                }
            }
        };
    }
}
