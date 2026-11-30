package worktimetracker;

import java.awt.BorderLayout;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

final class DayView extends JPanel {
    private final JTextField descriptionField = new JTextField(30);

    DayView(LocalDate date) {
        super(new BorderLayout(0, 12));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        add(new JLabel(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))), BorderLayout.NORTH);

        JTable entries = new JTable(new DefaultTableModel(new String[]{"Description", "Time in", "Time out"}, 0));
        add(new JScrollPane(entries), BorderLayout.CENTER);

        JLabel descriptionLabel = new JLabel("Description:");
        descriptionLabel.setLabelFor(descriptionField);
        JPanel descriptionInput = new JPanel(new BorderLayout(8, 0));
        descriptionInput.add(descriptionLabel, BorderLayout.WEST);
        descriptionInput.add(descriptionField, BorderLayout.CENTER);
        add(descriptionInput, BorderLayout.SOUTH);
    }

    void focusDescription() {
        descriptionField.requestFocusInWindow();
    }
}
