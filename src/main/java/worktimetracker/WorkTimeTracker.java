package worktimetracker;

import com.formdev.flatlaf.FlatLightLaf;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Clock;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

public final class WorkTimeTracker {
    private WorkTimeTracker() {
    }

    public static void main(String[] args) {
        setDefaultLookAndFeel();
        SwingUtilities.invokeLater(WorkTimeTracker::showWindow);
    }

    static void setDefaultLookAndFeel() {
        FlatLightLaf.setup();
    }

    private static void showWindow() {
        DayView dayView;
        try {
            TaskService service = new TaskService(new TaskRepository(databasePath()), Clock.systemDefaultZone());
            dayView = new DayView(service);
        } catch (IOException | SQLException exception) {
            JOptionPane.showMessageDialog(null, "Could not open the task database: " + exception.getMessage(),
                    "Work Time Tracker", JOptionPane.ERROR_MESSAGE);
            return;
        }

        JFrame window = new JFrame("Work Time Tracker");

        window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        window.setContentPane(dayView);
        window.pack();
        window.setLocationRelativeTo(null);
        dayView.focusDescription();
        window.setVisible(true);
    }

    private static Path databasePath() {
        String dataHome = System.getenv("XDG_DATA_HOME");
        Path dataDirectory = Path.of(System.getProperty("user.home"), ".local", "share");
        if (dataHome != null && !dataHome.isEmpty()) {
            Path path = Path.of(dataHome);
            if (path.isAbsolute()) {
                dataDirectory = path;
            }
        }
        return dataDirectory.resolve("work-time-tracker").resolve("tasks.db");
    }
}
