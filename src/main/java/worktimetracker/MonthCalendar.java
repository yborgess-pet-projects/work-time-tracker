package worktimetracker;

import com.github.lgooddatepicker.components.CalendarPanel;
import com.github.lgooddatepicker.components.DatePickerSettings;
import com.github.lgooddatepicker.optionalusertools.CalendarListener;
import com.github.lgooddatepicker.zinternaltools.CalendarSelectionEvent;
import com.github.lgooddatepicker.zinternaltools.HighlightInformation;
import com.github.lgooddatepicker.zinternaltools.YearMonthChangeEvent;
import java.awt.BorderLayout;
import java.awt.Color;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

final class MonthCalendar extends JPanel {
    private static final Color ENTRY_BACKGROUND = new Color(223, 237, 229);
    private static final Color ENTRY_TEXT = new Color(25, 79, 53);
    private static final HighlightInformation ENTRY_MARK =
            new HighlightInformation(ENTRY_BACKGROUND, ENTRY_TEXT, "Has entries");

    private final CalendarPanel calendar;
    private Set<LocalDate> markedDates = Set.of();
    private boolean updating;

    MonthCalendar(Consumer<LocalDate> selectDate, Consumer<YearMonth> browseMonth) {
        super(new BorderLayout(0, 6));
        DatePickerSettings settings = new DatePickerSettings();
        settings.setVisibleClearButton(false);
        settings.setHighlightPolicy(date -> markedDates.contains(date) ? ENTRY_MARK : null);
        calendar = new CalendarPanel(settings);
        calendar.addCalendarListener(new CalendarListener() {
            @Override
            public void selectedDateChanged(CalendarSelectionEvent event) {
                if (!updating && event.getNewDate() != null) {
                    selectDate.accept(event.getNewDate());
                }
            }

            @Override
            public void yearMonthChanged(YearMonthChangeEvent event) {
                if (!updating && !event.isDuplicate()) {
                    browseMonth.accept(event.getNewYearMonth());
                }
            }
        });
        add(calendar, BorderLayout.NORTH);

        JLabel legend = new JLabel("Has entries");
        legend.setOpaque(true);
        legend.setBackground(ENTRY_BACKGROUND);
        legend.setForeground(ENTRY_TEXT);
        legend.setBorder(BorderFactory.createEmptyBorder(2, 5, 2, 5));
        JPanel legendPanel = new JPanel(new BorderLayout());
        legendPanel.add(legend, BorderLayout.WEST);
        add(legendPanel, BorderLayout.CENTER);
    }

    YearMonth month() {
        return calendar.getDisplayedYearMonth();
    }

    void setMarkedDates(Set<LocalDate> dates) {
        markedDates = dates;
    }

    void showMonth(YearMonth month, LocalDate selected, Set<LocalDate> markedDates) {
        setMarkedDates(markedDates);
        updating = true;
        try {
            if (!selected.equals(calendar.getSelectedDate())) {
                calendar.setSelectedDateWithoutShowing(selected);
            }
            calendar.setDisplayedYearMonth(month);
        } finally {
            updating = false;
        }
    }
}
