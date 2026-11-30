package worktimetracker;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

final class DayView extends JPanel {
    private final TaskService service;
    private final JLabel dateLabel = new JLabel();
    private final JTextField descriptionField = new JTextField(30);
    private final DefaultTableModel entryTableModel =
            new DefaultTableModel(new String[]{"Description", "Time in", "Time out"}, 0) {
                @Override
                public boolean isCellEditable(int row, int column) {
                    return false;
                }
            };

    DayView(TaskService service) throws SQLException {
        super(new BorderLayout(0, 12));
        this.service = service;
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        add(dateLabel, BorderLayout.NORTH);
        add(new JScrollPane(new JTable(entryTableModel)), BorderLayout.CENTER);

        JLabel descriptionLabel = new JLabel("Description:");
        descriptionLabel.setLabelFor(descriptionField);
        JButton startButton = new JButton("Start");
        JButton stopButton = new JButton("Stop");
        descriptionField.addActionListener(event -> startTask());
        startButton.addActionListener(event -> startTask());
        stopButton.addActionListener(event -> stopTask());
        JPanel taskButtons = new JPanel(new FlowLayout(FlowLayout.TRAILING, 4, 0));
        taskButtons.add(startButton);
        taskButtons.add(stopButton);

        JPanel descriptionInput = new JPanel(new BorderLayout(8, 0));
        descriptionInput.add(descriptionLabel, BorderLayout.WEST);
        descriptionInput.add(descriptionField, BorderLayout.CENTER);
        descriptionInput.add(taskButtons, BorderLayout.EAST);
        add(descriptionInput, BorderLayout.SOUTH);
        showDay(service.today());
    }

    void focusDescription() {
        descriptionField.requestFocusInWindow();
    }

    private void startTask() {
        try {
            showDay(service.start(descriptionField.getText()));
            descriptionField.setText("");
        } catch (SQLException exception) {
            showError("Could not start the task: " + exception.getMessage());
        } catch (IllegalArgumentException exception) {
            showError(exception.getMessage());
        }
        focusDescription();
    }

    private void stopTask() {
        try {
            showDay(service.stop());
        } catch (SQLException exception) {
            showError("Could not stop the task: " + exception.getMessage());
        } catch (IllegalArgumentException exception) {
            showError(exception.getMessage());
        }
    }

    private void showDay(TaskService.Day day) {
        dateLabel.setText(day.date().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)));
        entryTableModel.setRowCount(0);
        for (TaskEntry entry : day.entries()) {
            String end = entry.endMinute() == null ? "Active" : formatTime(entry.endMinute());
            entryTableModel.addRow(new Object[]{entry.description(), formatTime(entry.startMinute()), end});
        }
    }

    private String formatTime(int minute) {
        return String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60);
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Work Time Tracker", JOptionPane.ERROR_MESSAGE);
    }
}
