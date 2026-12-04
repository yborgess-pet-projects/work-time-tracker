package worktimetracker;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatDarculaLaf;
import com.formdev.flatlaf.FlatIntelliJLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.themes.FlatMacDarkLaf;
import com.formdev.flatlaf.themes.FlatMacLightLaf;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Window;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.table.DefaultTableModel;

final class DayView extends JPanel {
    private final TaskService service;
    private final MonthCalendar calendar;
    private final JLabel dateLabel = new JLabel();
    private final JLabel totalLabel = new JLabel();
    private final JTextField descriptionField = new JTextField(30);
    private final DescriptionAutocomplete autocomplete;
    private final JButton startButton = new JButton("Start");
    private final JButton stopButton = new JButton("Stop");
    private final JButton addButton = new JButton("Add entry");
    private final JButton editButton = new JButton("Edit");
    private final JButton deleteButton = new JButton("Delete");
    private final DefaultTableModel entryTableModel =
            new DefaultTableModel(new String[]{"Description", "Time in", "Time out", "Time spent"}, 0) {
                @Override
                public boolean isCellEditable(int row, int column) {
                    return false;
                }
            };
    private final JTable entries = new JTable(entryTableModel);
    private final Timer clockTimer = new Timer(1000, event -> refreshClock());
    private TaskService.Day selectedDay;
    private LocalDate lastReconciledDate;

    DayView(TaskService service) throws SQLException {
        super(new BorderLayout(12, 0));
        this.service = service;
        autocomplete = new DescriptionAutocomplete(descriptionField, service);
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        calendar = new MonthCalendar(this::selectDate, this::loadCalendarMarks);
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.add(calendar, BorderLayout.NORTH);
        sidebar.add(createLookAndFeelSelector(), BorderLayout.SOUTH);
        add(sidebar, BorderLayout.WEST);
        add(createDayPanel(), BorderLayout.CENTER);

        showDay(service.today());
        lastReconciledDate = selectedDay.date();
        YearMonth month = YearMonth.from(selectedDay.date());
        calendar.showMonth(month, selectedDay.date(), service.datesWithEntries(month));
    }

    private JPanel createLookAndFeelSelector() {
        UIManager.LookAndFeelInfo[] flatThemes = {
                new UIManager.LookAndFeelInfo("FlatLaf Light", FlatLightLaf.class.getName()),
                new UIManager.LookAndFeelInfo("FlatLaf Dark", FlatDarkLaf.class.getName()),
                new UIManager.LookAndFeelInfo("FlatLaf IntelliJ", FlatIntelliJLaf.class.getName()),
                new UIManager.LookAndFeelInfo("FlatLaf Darcula", FlatDarculaLaf.class.getName()),
                new UIManager.LookAndFeelInfo("FlatLaf macOS Light", FlatMacLightLaf.class.getName()),
                new UIManager.LookAndFeelInfo("FlatLaf macOS Dark", FlatMacDarkLaf.class.getName())
        };
        for (UIManager.LookAndFeelInfo theme : flatThemes) {
            boolean installed = false;
            for (UIManager.LookAndFeelInfo option : UIManager.getInstalledLookAndFeels()) {
                if (option.getClassName().equals(theme.getClassName())) {
                    installed = true;
                    break;
                }
            }
            if (!installed) {
                UIManager.installLookAndFeel(theme);
            }
        }
        UIManager.LookAndFeelInfo[] options = UIManager.getInstalledLookAndFeels();
        JComboBox<String> selector = new JComboBox<>();
        int currentIndex = -1;
        for (int i = 0; i < options.length; i++) {
            selector.addItem(options[i].getName());
            if (options[i].getClassName().equals(UIManager.getLookAndFeel().getClass().getName())) {
                currentIndex = i;
            }
        }
        selector.setSelectedIndex(currentIndex);
        JLabel label = new JLabel("Look and feel: ");
        label.setLabelFor(selector);
        selector.addActionListener(event -> {
            int index = selector.getSelectedIndex();
            if (index < 0 || options[index].getClassName().equals(UIManager.getLookAndFeel().getClass().getName())) {
                return;
            }
            String previous = UIManager.getLookAndFeel().getClass().getName();
            try {
                UIManager.setLookAndFeel(options[index].getClassName());
                autocomplete.dismiss();
                Window[] windows = Window.getWindows();
                for (Window window : windows) {
                    if (window.isDisplayable()) {
                        SwingUtilities.updateComponentTreeUI(window);
                    }
                }
                if (SwingUtilities.getWindowAncestor(this) == null) {
                    SwingUtilities.updateComponentTreeUI(this);
                }
            } catch (ClassNotFoundException | InstantiationException | IllegalAccessException
                     | UnsupportedLookAndFeelException exception) {
                int previousIndex = -1;
                for (int i = 0; i < options.length; i++) {
                    if (options[i].getClassName().equals(previous)) {
                        previousIndex = i;
                        break;
                    }
                }
                selector.setSelectedIndex(previousIndex);
                showError("Could not change the look and feel: " + exception.getMessage());
            }
        });
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        panel.add(label);
        panel.add(selector);
        return panel;
    }

    @Override
    public void addNotify() {
        super.addNotify();
        clockTimer.start();
    }

    @Override
    public void removeNotify() {
        clockTimer.stop();
        autocomplete.dismiss();
        super.removeNotify();
    }

    private JPanel createDayPanel() {
        entries.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        entries.getSelectionModel().addListSelectionListener(event -> updateButtons());

        addButton.addActionListener(event -> editEntry(null));
        editButton.addActionListener(event -> editEntry(selectedEntry()));
        deleteButton.addActionListener(event -> deleteEntry());
        JPanel entryButtons = new JPanel(new FlowLayout(FlowLayout.TRAILING, 4, 0));
        entryButtons.add(addButton);
        entryButtons.add(editButton);
        entryButtons.add(deleteButton);
        JPanel heading = new JPanel(new BorderLayout(8, 0));
        JPanel daySummary = new JPanel(new BorderLayout(0, 3));
        daySummary.add(dateLabel, BorderLayout.NORTH);
        daySummary.add(totalLabel, BorderLayout.SOUTH);
        heading.add(daySummary, BorderLayout.CENTER);
        heading.add(entryButtons, BorderLayout.EAST);

        JLabel descriptionLabel = new JLabel("Description:");
        descriptionLabel.setLabelFor(descriptionField);
        descriptionField.addActionListener(event -> {
            autocomplete.acceptSelection();
            startTask();
        });
        startButton.addActionListener(event -> startTask());
        stopButton.addActionListener(event -> stopTask());
        JPanel taskButtons = new JPanel(new FlowLayout(FlowLayout.TRAILING, 4, 0));
        taskButtons.add(startButton);
        taskButtons.add(stopButton);

        JPanel descriptionInput = new JPanel(new BorderLayout(8, 0));
        descriptionInput.add(descriptionLabel, BorderLayout.WEST);
        descriptionInput.add(descriptionField, BorderLayout.CENTER);
        descriptionInput.add(taskButtons, BorderLayout.EAST);

        JPanel dayPanel = new JPanel(new BorderLayout(0, 12));
        dayPanel.add(heading, BorderLayout.NORTH);
        dayPanel.add(new JScrollPane(entries), BorderLayout.CENTER);
        dayPanel.add(descriptionInput, BorderLayout.SOUTH);
        return dayPanel;
    }

    void focusDescription() {
        descriptionField.requestFocusInWindow();
    }

    private void startTask() {
        autocomplete.dismiss();
        if (!canChangeSelectedDay()) {
            return;
        }
        try {
            showDay(service.start(descriptionField.getText()));
            descriptionField.setText("");
            showMonth(YearMonth.from(selectedDay.date()));
        } catch (SQLException exception) {
            showError("Could not start the task: " + exception.getMessage());
        } catch (IllegalArgumentException exception) {
            showError(exception.getMessage());
        }
        focusDescription();
    }

    private void stopTask() {
        if (!canChangeSelectedDay()) {
            return;
        }
        try {
            showDay(service.stop());
            showMonth(YearMonth.from(selectedDay.date()));
        } catch (SQLException exception) {
            showError("Could not stop the task: " + exception.getMessage());
        } catch (IllegalArgumentException exception) {
            showError(exception.getMessage());
        }
    }

    private void selectDate(LocalDate date) {
        autocomplete.dismiss();
        try {
            showDay(service.day(date));
        } catch (SQLException exception) {
            showError("Could not load the day: " + exception.getMessage());
            showMonth(calendar.month());
        }
    }

    private void showMonth(YearMonth month) {
        try {
            calendar.showMonth(month, selectedDay.date(), service.datesWithEntries(month));
        } catch (SQLException exception) {
            showError("Could not load calendar marks: " + exception.getMessage());
        }
    }

    private void loadCalendarMarks(YearMonth month) {
        try {
            calendar.setMarkedDates(service.datesWithEntries(month));
        } catch (SQLException exception) {
            calendar.setMarkedDates(Set.of());
            showError("Could not load calendar marks: " + exception.getMessage());
        }
    }

    private void editEntry(TaskEntry original) {
        if (!canChangeSelectedDay()) {
            return;
        }
        TaskService.Day saved = EntryEditor.show(this, service, selectedDay.date(), original);
        if (saved != null) {
            showDay(saved);
            showMonth(calendar.month());
        }
    }

    private void deleteEntry() {
        TaskEntry entry = selectedEntry();
        if (entry == null || !canChangeSelectedDay()) {
            return;
        }
        int choice = JOptionPane.showOptionDialog(this, "Delete this entry?", "Delete entry",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE, null,
                new String[]{"Delete", "Cancel"}, "Cancel");
        if (choice != 0) {
            return;
        }
        try {
            showDay(service.delete(entry));
            showMonth(calendar.month());
        } catch (SQLException exception) {
            showError("Could not delete the entry: " + exception.getMessage());
        } catch (IllegalArgumentException exception) {
            showError(exception.getMessage());
        }
    }

    private void showDay(TaskService.Day day) {
        entries.clearSelection();
        selectedDay = day;
        dateLabel.setText(day.date().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)));
        entryTableModel.setRowCount(0);
        for (TaskEntry entry : day.entries()) {
            String end = entry.endMinute() == null ? "Active" : EntryEditor.formatTime(entry.endMinute());
            entryTableModel.addRow(new Object[]{entry.description(), EntryEditor.formatTime(entry.startMinute()), end, ""});
        }
        updateButtons();
        updateDurations();
    }

    void refreshClock() {
        LocalDate today = service.currentDate();
        if (!today.equals(lastReconciledDate)) {
            try {
                service.reconcileMidnight(today);
                showDay(service.day(selectedDay.date()));
                lastReconciledDate = today;
            } catch (SQLException exception) {
                totalLabel.setText("Could not close the previous day's task: " + exception.getMessage());
            }
            return;
        }
        updateDurations();
    }

    private void updateDurations() {
        int total = 0;
        for (int row = 0; row < selectedDay.entries().size(); row++) {
            int minutes = service.workedMinutes(selectedDay.entries().get(row));
            entryTableModel.setValueAt(formatDuration(minutes), row, 3);
            total += minutes;
        }
        totalLabel.setText("Total worked time: " + formatDuration(total));
    }

    private String formatDuration(int minutes) {
        return minutes / 60 + " h " + minutes % 60 + " min";
    }

    private TaskEntry selectedEntry() {
        int row = entries.getSelectedRow();
        return row < 0 ? null : selectedDay.entries().get(entries.convertRowIndexToModel(row));
    }

    private boolean canChangeSelectedDay() {
        return !selectedDay.date().isAfter(service.currentDate());
    }

    private void updateButtons() {
        boolean editable = canChangeSelectedDay();
        boolean rowSelected = entries.getSelectedRow() >= 0;
        if (!editable) {
            autocomplete.dismiss();
        }
        descriptionField.setEnabled(editable);
        startButton.setEnabled(editable);
        stopButton.setEnabled(editable);
        addButton.setEnabled(editable);
        editButton.setEnabled(editable && rowSelected);
        deleteButton.setEnabled(editable && rowSelected);
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Work Time Tracker", JOptionPane.ERROR_MESSAGE);
    }
}
