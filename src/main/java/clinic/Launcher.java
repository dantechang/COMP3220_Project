package clinic;

/**
 * Starts the app from a class that does not extend Application.
 * Needed so the app runs from VS Code / IntelliJ "Run" with JavaFX
 * on the classpath (otherwise: "JavaFX runtime components are missing").
 */
public class Launcher {

    public static void main(String[] args) {
        ClinicApp.main(args);
    }
}
