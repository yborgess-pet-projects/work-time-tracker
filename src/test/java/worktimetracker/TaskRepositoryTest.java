package worktimetracker;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskRepositoryTest {
    private static final LocalDate DATE = LocalDate.of(2026, 11, 30);

    @TempDir
    Path tempDir;

    private Path database;
    private TaskRepository repository;

    @BeforeEach
    void setUp() throws Exception {
        database = tempDir.resolve("data").resolve("tasks.db");
        repository = new TaskRepository(database);
    }

    @Test
    void createsVersionOneAndPersistsSameMinuteSwitchesInIdOrder() throws Exception {
        TaskEntry first = repository.start("First", DATE, 540).getFirst();
        List<TaskEntry> entries = repository.start("Second", DATE, 540);

        assertEquals(entries, new TaskRepository(database).entriesOn(DATE));
        assertEquals(first.id(), entries.getFirst().id());
        assertEquals(540, entries.getFirst().endMinute());
        assertNull(entries.getLast().endMinute());
        try (var connection = connect(); var statement = connection.createStatement();
             var result = statement.executeQuery("PRAGMA user_version")) {
            assertTrue(result.next());
            assertEquals(1, result.getInt(1));
        }
    }

    @Test
    void failedInsertRollsBackClosingThePreviousTask() throws Exception {
        List<TaskEntry> beforeSwitch = repository.start("Review PR", DATE, 540);
        try (var connection = connect(); var statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TRIGGER reject_switch BEFORE INSERT ON task_entry
                    BEGIN
                        SELECT RAISE(ABORT, 'forced insert failure');
                    END
                    """);
        }

        SQLException failure = assertThrows(SQLException.class, () -> repository.start("Meeting", DATE, 615));
        assertTrue(failure.getMessage().contains("forced insert failure"));
        assertEquals(beforeSwitch, new TaskRepository(database).entriesOn(DATE));
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + database.toUri().toASCIIString());
    }
}
