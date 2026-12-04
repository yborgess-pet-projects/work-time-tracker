package worktimetracker;

import java.awt.Component;
import java.awt.Container;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class DayViewTest {
    @TempDir
    Path tempDir;

    @Test
    void displaysAndRefreshesTimeSpentWithoutLosingSelection() throws Exception {
        LocalDate date = LocalDate.of(2026, 11, 30);
        AtomicReference<Instant> now = new AtomicReference<>(date.atTime(11, 0).toInstant(ZoneOffset.UTC));
        Clock clock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return Clock.fixed(now.get(), zone);
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        };
        TaskService service = new TaskService(new TaskRepository(tempDir.resolve("tasks.db")), clock);
        service.save(date, null, "Completed", 540, 615);
        service.start("Active");

        SwingUtilities.invokeAndWait(() -> {
            try {
                DayView view = new DayView(service);
                JTable table = findTable(view);
                assertNotNull(table);
                assertEquals("Time spent", table.getColumnName(3));
                assertEquals("1 h 15 min", table.getValueAt(0, 3));
                assertEquals("0 h 0 min", table.getValueAt(1, 3));
                table.setRowSelectionInterval(1, 1);

                now.set(date.atTime(11, 5).toInstant(ZoneOffset.UTC));
                view.refreshClock();
                assertEquals("0 h 5 min", table.getValueAt(1, 3));
                assertEquals(1, table.getSelectedRow());
                assertNotNull(findLabel(view, "Total worked time: 1 h 20 min"));
            } catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        });
    }

    private JTable findTable(Container container) {
        for (Component component : container.getComponents()) {
            if (component instanceof JTable table) {
                return table;
            }
            if (component instanceof Container child) {
                JTable table = findTable(child);
                if (table != null) {
                    return table;
                }
            }
        }
        return null;
    }

    private JLabel findLabel(Container container, String text) {
        for (Component component : container.getComponents()) {
            if (component instanceof JLabel label && text.equals(label.getText())) {
                return label;
            }
            if (component instanceof Container child) {
                JLabel label = findLabel(child, text);
                if (label != null) {
                    return label;
                }
            }
        }
        return null;
    }
}
