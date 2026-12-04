package worktimetracker;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskServiceTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 30);

    @TempDir
    Path tempDir;

    private MutableClock clock;
    private TaskService service;

    @BeforeEach
    void setUp() throws Exception {
        clock = new MutableClock(new AtomicReference<>(Instant.EPOCH), ZoneOffset.UTC);
        service = openService();
    }

    @Test
    void suggestsDistinctDescriptionsByMatchingWordPrefixesInRecentOrder() throws Exception {
        clock.set(MONDAY.atTime(12, 0));
        service.save(MONDAY.minusDays(1), null, "Review PR", 600, 615);
        service.save(MONDAY, null, "Review release PR", 600, 615);
        service.save(MONDAY, null, "review PR", 615, 630);
        service.save(MONDAY, null, "Preview PR", 630, 645);
        service.save(MONDAY, null, "PR review", 645, 660);

        assertEquals(List.of("review PR", "Review release PR"), service.suggestDescriptions("REV pr"));
        assertEquals(List.of("PR review"), service.suggestDescriptions("pr rev"));
        assertTrue(service.suggestDescriptions("rev rev").isEmpty());
        assertTrue(service.suggestDescriptions("  ").isEmpty());
    }

    @Test
    void totalIncludesActiveWholeMinutesAndExcludesGaps() throws Exception {
        clock.set(MONDAY.atTime(9, 0));
        service.start("Review PR");
        clock.set(MONDAY.atTime(10, 15));
        service.start("Team meeting");
        clock.set(MONDAY.atTime(10, 45));
        service.stop();
        clock.set(MONDAY.atTime(11, 0));
        TaskService.Day day = service.start("Next task");

        clock.set(MONDAY.atTime(11, 4, 59));
        assertEquals(109, service.workedMinutes(day));
        assertEquals(75, service.workedMinutes(day.entries().get(0)));
        assertEquals(30, service.workedMinutes(day.entries().get(1)));
        assertEquals(4, service.workedMinutes(day.entries().get(2)));
        clock.set(MONDAY.atTime(11, 5));
        assertEquals(110, service.workedMinutes(day));
        assertEquals(5, service.workedMinutes(day.entries().get(2)));
    }

    @Test
    void activeEntryDurationIsClampedAndCappedAtMidnight() throws Exception {
        clock.set(MONDAY.atTime(23, 50));
        TaskEntry active = service.start("Overnight").entries().getFirst();

        clock.set(MONDAY.atTime(23, 45));
        assertEquals(0, service.workedMinutes(active));
        clock.set(MONDAY.plusDays(1).atTime(8, 0));
        assertEquals(10, service.workedMinutes(active));
        clock.set(MONDAY.minusDays(1).atTime(8, 0));
        assertEquals(0, service.workedMinutes(active));
    }

    @Test
    void backfillAndCorrectionsUpdateOnlyTheSelectedDaysTotal() throws Exception {
        clock.set(MONDAY.atTime(11, 5));
        service.start("Today");
        LocalDate yesterday = MONDAY.minusDays(1);

        TaskService.Day added = service.save(yesterday, null, "Review", 840, 870);
        assertEquals(30, service.workedMinutes(added));
        TaskEntry original = added.entries().getFirst();
        TaskService.Day edited = service.save(yesterday, original, "Review", 840, 885);
        assertEquals(45, service.workedMinutes(edited));
        assertEquals(0, service.workedMinutes(service.delete(edited.entries().getFirst())));
        assertNull(service.today().entries().getFirst().endMinute());
    }

    @Test
    void startupClosesAnOvernightTaskOnlyAfterItsStartDate() throws Exception {
        clock.set(MONDAY.atTime(23, 50));
        service.start("Before midnight");
        clock.set(MONDAY.atTime(23, 55));
        assertNull(openService().today().entries().getFirst().endMinute());

        clock.set(MONDAY.plusDays(1).atStartOfDay());
        TaskService reopened = openService();
        assertTrue(reopened.today().entries().isEmpty());
        TaskService.Day previousDay = reopened.day(MONDAY);
        assertEquals(1440, previousDay.entries().getFirst().endMinute());
        assertEquals(10, reopened.workedMinutes(previousDay));
    }

    @Test
    void reconciliationAfterSleepCapsTheOriginalDayAndKeepsTheCurrentTaskActive() throws Exception {
        clock.set(MONDAY.atTime(23, 50));
        service.start("Before sleep");

        LocalDate resumeDate = MONDAY.plusDays(3);
        clock.set(resumeDate.atTime(8, 0));
        service.reconcileMidnight(service.currentDate());
        assertEquals(1440, service.day(MONDAY).entries().getFirst().endMinute());
        assertTrue(service.day(resumeDate).entries().isEmpty());

        service.start("After resume");
        service.reconcileMidnight(service.currentDate());
        assertNull(service.day(resumeDate).entries().getFirst().endMinute());
    }

    private TaskService openService() throws Exception {
        return new TaskService(new TaskRepository(tempDir.resolve("tasks.db")), clock);
    }

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> time;
        private final ZoneId zone;

        MutableClock(AtomicReference<Instant> time, ZoneId zone) {
            this.time = time;
            this.zone = zone;
        }

        void set(LocalDateTime dateTime) {
            time.set(dateTime.atZone(zone).toInstant());
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(time, zone);
        }

        @Override
        public Instant instant() {
            return time.get();
        }
    }
}
