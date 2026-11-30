package worktimetracker;

import java.time.LocalDate;

record TaskEntry(long id, String description, LocalDate workDate, int startMinute, Integer endMinute) {
}
