package worktimetracker;

import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

final class TaskService {
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}\\p{N}]+");
    private final TaskRepository repository;
    private final Clock clock;

    TaskService(TaskRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    Day today() throws SQLException {
        LocalDate date = currentDate();
        reconcileMidnight(date);
        return day(date);
    }

    LocalDate currentDate() {
        return LocalDate.now(clock);
    }

    Day day(LocalDate date) throws SQLException {
        return new Day(date, repository.entriesOn(date));
    }

    void reconcileMidnight(LocalDate today) throws SQLException {
        repository.reconcileMidnight(today);
    }

    int workedMinutes(Day day) {
        LocalDateTime now = LocalDateTime.now(clock);
        return day.entries().stream().mapToInt(entry -> workedMinutes(entry, now)).sum();
    }

    int workedMinutes(TaskEntry entry) {
        return workedMinutes(entry, LocalDateTime.now(clock));
    }

    private int workedMinutes(TaskEntry entry, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        int activeEnd;
        if (entry.workDate().isBefore(today)) {
            activeEnd = 1440;
        } else {
            activeEnd = entry.workDate().equals(today) ? minuteOfDay(now) : 0;
        }
        int end = entry.endMinute() == null ? activeEnd : entry.endMinute();
        return Math.max(0, end - entry.startMinute());
    }

    Set<LocalDate> datesWithEntries(YearMonth month) throws SQLException {
        return repository.datesWithEntries(month);
    }

    List<String> suggestDescriptions(String query) throws SQLException {
        List<String> prefixes = WORD.matcher(query.toLowerCase(Locale.ROOT)).results()
                .map(match -> match.group()).toList();
        if (prefixes.isEmpty()) {
            return List.of();
        }
        Set<String> seen = new HashSet<>();
        return repository.recentDescriptions().stream()
                .filter(description -> seen.add(description.toLowerCase(Locale.ROOT)))
                .filter(description -> matchesWords(description, prefixes))
                .limit(8)
                .toList();
    }

    private boolean matchesWords(String description, List<String> prefixes) {
        var words = WORD.matcher(description.toLowerCase(Locale.ROOT));
        int matched = 0;
        while (words.find()) {
            if (words.group().startsWith(prefixes.get(matched))) {
                matched++;
                if (matched == prefixes.size()) {
                    return true;
                }
            }
        }
        return false;
    }

    Day start(String description) throws SQLException {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate date = now.toLocalDate();
        return new Day(date, repository.start(description.strip(), date, minuteOfDay(now)));
    }

    Day stop() throws SQLException {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate date = now.toLocalDate();
        return new Day(date, repository.stop(date, minuteOfDay(now)));
    }

    Day save(LocalDate date, TaskEntry original, String description, int start, Integer end) throws SQLException {
        int latestMinute = latestMinute(date);
        boolean active = original != null && original.endMinute() == null;
        if (active != (end == null)) {
            throw new IllegalArgumentException("An edit must keep the task's active status.");
        }
        long id = original == null ? 0 : original.id();
        var entry = new TaskEntry(id, description.strip(), date, start, end);
        return new Day(date, repository.save(entry, original, latestMinute));
    }

    Day delete(TaskEntry entry) throws SQLException {
        latestMinute(entry.workDate());
        return new Day(entry.workDate(), repository.delete(entry));
    }

    private int latestMinute(LocalDate date) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (date.isAfter(now.toLocalDate())) {
            throw new IllegalArgumentException("Future dates are read-only.");
        }
        return date.equals(now.toLocalDate()) ? minuteOfDay(now) : 1440;
    }

    private int minuteOfDay(LocalDateTime time) {
        return time.getHour() * 60 + time.getMinute();
    }

    record Day(LocalDate date, List<TaskEntry> entries) {
    }
}
