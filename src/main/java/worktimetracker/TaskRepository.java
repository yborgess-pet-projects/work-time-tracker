package worktimetracker;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class TaskRepository {
    private final String databaseUrl;

    TaskRepository(Path database) throws IOException, SQLException {
        Path absolutePath = database.toAbsolutePath();
        Files.createDirectories(absolutePath.getParent());
        databaseUrl = "jdbc:sqlite:" + absolutePath.toUri().toASCIIString();

        inTransaction(connection -> {
            initializeSchema(connection);
            return null;
        });
    }

    private void initializeSchema(Connection connection) throws SQLException {
        try (var statement = connection.createStatement()) {
            int version;
            try (var result = statement.executeQuery("PRAGMA user_version")) {
                version = result.getInt(1);
            }
            if (version == 1) {
                return;
            }
            if (version != 0) {
                throw new SQLException("Unsupported task database version: " + version);
            }

            statement.executeUpdate("""
                    CREATE TABLE task_entry (
                        id INTEGER PRIMARY KEY,
                        description TEXT NOT NULL CHECK (length(trim(description)) > 0),
                        work_date TEXT NOT NULL,
                        start_minute INTEGER NOT NULL CHECK (start_minute BETWEEN 0 AND 1439),
                        end_minute INTEGER CHECK (end_minute BETWEEN start_minute AND 1440)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE UNIQUE INDEX task_entry_single_active
                    ON task_entry ((1)) WHERE end_minute IS NULL
                    """);
            statement.executeUpdate("CREATE INDEX task_entry_by_day ON task_entry (work_date, start_minute)");
            statement.executeUpdate("PRAGMA user_version = 1");
        }
    }

    List<TaskEntry> entriesOn(LocalDate date) throws SQLException {
        try (var connection = DriverManager.getConnection(databaseUrl)) {
            return entriesOn(connection, date);
        }
    }

    List<String> recentDescriptions() throws SQLException {
        try (var connection = DriverManager.getConnection(databaseUrl);
             var statement = connection.createStatement();
             var result = statement.executeQuery("""
                     SELECT description FROM task_entry ORDER BY work_date DESC, start_minute DESC, id DESC
                     """)) {
            Set<String> descriptions = new LinkedHashSet<>();
            while (result.next()) {
                descriptions.add(result.getString(1));
            }
            return List.copyOf(descriptions);
        }
    }

    List<TaskEntry> start(String description, LocalDate date, int minute) throws SQLException {
        return inTransaction(connection -> {
            closeActive(connection, date, minute);
            save(connection, new TaskEntry(0, description, date, minute, null), minute);
            return entriesOn(connection, date);
        });
    }

    List<TaskEntry> stop(LocalDate date, int minute) throws SQLException {
        return inTransaction(connection -> {
            closeActive(connection, date, minute);
            return entriesOn(connection, date);
        });
    }

    void reconcileMidnight(LocalDate today) throws SQLException {
        inTransaction(connection -> {
            try (var statement = connection.prepareStatement("""
                    UPDATE task_entry SET end_minute = 1440
                    WHERE end_minute IS NULL AND work_date < ?
                    """)) {
                statement.setString(1, today.toString());
                statement.executeUpdate();
            }
            return null;
        });
    }

    private void closeActive(Connection connection, LocalDate date, int minute) throws SQLException {
        TaskEntry active;
        try (var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT * FROM task_entry WHERE end_minute IS NULL")) {
            if (!result.next()) {
                return;
            }
            active = readEntry(result);
        }

        if (active.workDate().isAfter(date)
                || (active.workDate().equals(date) && minute < active.startMinute())) {
            throw new IllegalArgumentException("The current time is before the active task's start time.");
        }

        int endMinute = active.workDate().equals(date) ? minute : 1440;
        save(connection, new TaskEntry(active.id(), active.description(), active.workDate(),
                active.startMinute(), endMinute), endMinute);
    }

    Set<LocalDate> datesWithEntries(YearMonth month) throws SQLException {
        try (var connection = DriverManager.getConnection(databaseUrl);
             var statement = connection.prepareStatement("""
                     SELECT DISTINCT work_date FROM task_entry WHERE work_date BETWEEN ? AND ?
                     """)) {
            statement.setString(1, month.atDay(1).toString());
            statement.setString(2, month.atEndOfMonth().toString());
            try (var result = statement.executeQuery()) {
                Set<LocalDate> dates = new HashSet<>();
                while (result.next()) {
                    dates.add(LocalDate.parse(result.getString(1)));
                }
                return dates;
            }
        }
    }

    List<TaskEntry> save(TaskEntry entry, TaskEntry original, int latestMinute) throws SQLException {
        return inTransaction(connection -> {
            if (original != null) {
                checkUnchanged(connection, original);
            }
            save(connection, entry, latestMinute);
            return entriesOn(connection, entry.workDate());
        });
    }

    List<TaskEntry> delete(TaskEntry entry) throws SQLException {
        return inTransaction(connection -> {
            checkUnchanged(connection, entry);
            try (var statement = connection.prepareStatement("DELETE FROM task_entry WHERE id = ?")) {
                statement.setLong(1, entry.id());
                statement.executeUpdate();
            }
            return entriesOn(connection, entry.workDate());
        });
    }

    private void checkUnchanged(Connection connection, TaskEntry original) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT * FROM task_entry WHERE id = ?")) {
            statement.setLong(1, original.id());
            try (var result = statement.executeQuery()) {
                if (!result.next() || !original.equals(readEntry(result))) {
                    throw new IllegalArgumentException("This entry changed. Select the date again and retry.");
                }
            }
        }
    }

    private void save(Connection connection, TaskEntry entry, int latestMinute) throws SQLException {
        validateInterval(connection, entry, latestMinute);
        if (entry.id() == 0) {
            try (var statement = connection.prepareStatement("""
                    INSERT INTO task_entry (description, work_date, start_minute, end_minute) VALUES (?, ?, ?, ?)
                    """)) {
                bindEntry(statement, entry);
                statement.executeUpdate();
            }
        } else {
            try (var statement = connection.prepareStatement("""
                    UPDATE task_entry SET description = ?, work_date = ?, start_minute = ?, end_minute = ?
                    WHERE id = ?
                    """)) {
                bindEntry(statement, entry);
                statement.setLong(5, entry.id());
                statement.executeUpdate();
            }
        }
    }

    private void bindEntry(PreparedStatement statement, TaskEntry entry) throws SQLException {
        statement.setString(1, entry.description());
        statement.setString(2, entry.workDate().toString());
        statement.setInt(3, entry.startMinute());
        statement.setObject(4, entry.endMinute());
    }

    private void validateInterval(Connection connection, TaskEntry entry, int latestMinute) throws SQLException {
        if (entry.description().isBlank()) {
            throw new IllegalArgumentException("Enter a task description.");
        }
        int start = entry.startMinute();
        Integer end = entry.endMinute();
        if (start < 0 || start > 1439 || (end != null && (end < start || end > 1440))) {
            throw new IllegalArgumentException("Enter a valid interval. Time out must be at or after time in.");
        }
        if (start > latestMinute || (end != null && end > latestMinute)) {
            throw new IllegalArgumentException("An entry cannot extend into the future.");
        }
        if (end != null && end == start) {
            return;
        }
        try (var statement = connection.prepareStatement("""
                SELECT 1 FROM task_entry
                WHERE work_date = ? AND id <> ?
                  AND start_minute < ? AND COALESCE(end_minute, 1440) > ?
                  AND COALESCE(end_minute, 1440) > start_minute
                LIMIT 1
                """)) {
            statement.setString(1, entry.workDate().toString());
            statement.setLong(2, entry.id());
            statement.setInt(3, end == null ? 1440 : end);
            statement.setInt(4, start);
            try (var result = statement.executeQuery()) {
                if (result.next()) {
                    throw new IllegalArgumentException("The interval overlaps a saved entry.");
                }
            }
        }
    }

    private List<TaskEntry> entriesOn(Connection connection, LocalDate date) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT * FROM task_entry WHERE work_date = ? ORDER BY start_minute, id
                """)) {
            statement.setString(1, date.toString());
            try (var result = statement.executeQuery()) {
                List<TaskEntry> entries = new ArrayList<>();
                while (result.next()) {
                    entries.add(readEntry(result));
                }
                return entries;
            }
        }
    }

    private TaskEntry readEntry(ResultSet result) throws SQLException {
        int endMinute = result.getInt("end_minute");
        Integer end = result.wasNull() ? null : endMinute;
        return new TaskEntry(result.getLong("id"), result.getString("description"),
                LocalDate.parse(result.getString("work_date")), result.getInt("start_minute"), end);
    }

    private <T> T inTransaction(Transaction<T> transaction) throws SQLException {
        try (var connection = DriverManager.getConnection(databaseUrl);
             var statement = connection.createStatement()) {
            statement.execute("PRAGMA busy_timeout = 1000");
            statement.execute("BEGIN IMMEDIATE");
            try {
                T result = transaction.run(connection);
                statement.execute("COMMIT");
                return result;
            } catch (SQLException | RuntimeException failure) {
                try {
                    statement.execute("ROLLBACK");
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        }
    }

    @FunctionalInterface
    private interface Transaction<T> {
        T run(Connection connection) throws SQLException;
    }
}
