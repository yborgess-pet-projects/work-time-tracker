package worktimetracker;

import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

final class TaskService {
    private final TaskRepository repository;
    private final Clock clock;

    TaskService(TaskRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    Day today() throws SQLException {
        LocalDate date = LocalDate.now(clock);
        return new Day(date, repository.entriesOn(date));
    }

    Day start(String description) throws SQLException {
        if (description.isBlank()) {
            throw new IllegalArgumentException("Enter a task description.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate date = now.toLocalDate();
        return new Day(date, repository.start(description.strip(), date, minuteOfDay(now)));
    }

    Day stop() throws SQLException {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate date = now.toLocalDate();
        return new Day(date, repository.stop(date, minuteOfDay(now)));
    }

    private int minuteOfDay(LocalDateTime time) {
        return time.getHour() * 60 + time.getMinute();
    }

    record Day(LocalDate date, List<TaskEntry> entries) {
    }
}
