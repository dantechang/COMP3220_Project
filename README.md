# COMP3220_Project
This is a group project for Comp 3220 which is for a clinical appointment system 

## How to run

Install JDK 17 or newer and Apache Maven. From the project folder containing `pom.xml`, run:

```bash
mvn javafx:run
```

The Clinic Booking window opens. It is the clinic receptionist's screen: staff book and cancel appointments for patients, and the appointment list shows one day at a time (all doctors, or the selected doctor). On the first run, Maven needs internet access to download dependencies. The running application uses a local SQLite database at `data/clinic.db`. Launch it from the same project folder each time to reopen the same database.
