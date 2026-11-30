package worktimetracker;

import java.time.LocalDate;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;

public final class WorkTimeTracker {
    private WorkTimeTracker() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(WorkTimeTracker::showWindow);
    }

    private static void showWindow() {
        JFrame window = new JFrame("Work Time Tracker");
        DayView dayView = new DayView(LocalDate.now());

        window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        window.setContentPane(dayView);
        window.pack();
        window.setLocationRelativeTo(null);
        dayView.focusDescription();
        window.setVisible(true);
    }
}
