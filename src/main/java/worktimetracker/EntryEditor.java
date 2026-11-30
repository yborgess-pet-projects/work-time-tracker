package worktimetracker;

import java.awt.Component;
import java.awt.GridLayout;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Locale;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

final class EntryEditor {
    private EntryEditor() {
    }

    static TaskService.Day show(Component parent, TaskService service, LocalDate date, TaskEntry original) {
        boolean active = original != null && original.endMinute() == null;
        JTextField description = new JTextField(original == null ? "" : original.description(), 24);
        JTextField start = new JTextField(original == null ? "" : formatTime(original.startMinute()));
        JTextField end = new JTextField(original == null ? ""
                : active ? "Active" : formatTime(original.endMinute()));
        end.setEditable(!active);

        JPanel fields = new JPanel(new GridLayout(0, 2, 8, 8));
        addField(fields, "Description", description);
        addField(fields, "Time in (HH:mm)", start);
        addField(fields, "Time out (HH:mm)", end);
        String title = (original == null ? "Add entry — " : "Edit entry — ") + date;

        while (JOptionPane.showConfirmDialog(parent, fields, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            try {
                int startMinute = parseTime(start.getText(), "Time in", false);
                Integer endMinute = active ? null : parseTime(end.getText(), "Time out", true);
                return service.save(date, original, description.getText(), startMinute, endMinute);
            } catch (IllegalArgumentException exception) {
                JOptionPane.showMessageDialog(parent, exception.getMessage(), title, JOptionPane.ERROR_MESSAGE);
            } catch (SQLException exception) {
                JOptionPane.showMessageDialog(parent, "Could not save the entry: " + exception.getMessage(),
                        title, JOptionPane.ERROR_MESSAGE);
            }
        }
        return null;
    }

    static String formatTime(int minute) {
        return String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60);
    }

    private static int parseTime(String text, String field, boolean allowMidnight) {
        String time = text.strip();
        if (time.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]")) {
            return Integer.parseInt(time.substring(0, 2)) * 60 + Integer.parseInt(time.substring(3));
        }
        if (allowMidnight && "24:00".equals(time)) {
            return 1440;
        }
        throw new IllegalArgumentException(field + " must use HH:mm" + (allowMidnight ? " (up to 24:00)." : "."));
    }

    private static void addField(JPanel fields, String label, JTextField input) {
        JLabel fieldLabel = new JLabel(label);
        fieldLabel.setLabelFor(input);
        fields.add(fieldLabel);
        fields.add(input);
    }
}
