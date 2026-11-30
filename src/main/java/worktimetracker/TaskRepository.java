package worktimetracker;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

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

    List<TaskEntry> start(String description, LocalDate date, int minute) throws SQLException {
        return inTransaction(connection -> {
            closeActive(connection, date, minute);
            try (var statement = connection.prepareStatement("""
                    SELECT 1 FROM task_entry
                    WHERE work_date = ? AND end_minute > ? AND end_minute > start_minute
                    LIMIT 1
                    """)) {
                statement.setString(1, date.toString());
                statement.setInt(2, minute);
                try (var result = statement.executeQuery()) {
                    if (result.next()) {
                        throw new IllegalArgumentException("The start time overlaps a saved entry.");
                    }
                }
            }
            try (var statement = connection.prepareStatement("""
                    INSERT INTO task_entry (description, work_date, start_minute)
                    VALUES (?, ?, ?)
                    """)) {
                statement.setString(1, description);
                statement.setString(2, date.toString());
                statement.setInt(3, minute);
                statement.executeUpdate();
            }
            return entriesOn(connection, date);
        });
    }

    List<TaskEntry> stop(LocalDate date, int minute) throws SQLException {
        return inTransaction(connection -> {
            closeActive(connection, date, minute);
            return entriesOn(connection, date);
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

        try (var statement = connection.prepareStatement("UPDATE task_entry SET end_minute = ? WHERE id = ?")) {
            statement.setInt(1, active.workDate().equals(date) ? minute : 1440);
            statement.setLong(2, active.id());
            statement.executeUpdate();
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
