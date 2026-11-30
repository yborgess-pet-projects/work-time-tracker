# SPEC 01 — Work Time Tracker

> **Status:** Approved  
> **Depends on:** None  
> **Date:** 2026-11-30 20:09 UTC  
> **Objective:** Track a workday from the Fedora GNOME desktop by typing a task description and pressing Enter whenever work switches.

## Scope

Launch **Work Time Tracker** from the GNOME application menu. It opens on today, with a month calendar on the left, the selected day’s chronological task list on the right, and keyboard focus in the description field. Each row shows a description, time in, and time out. The running row is visibly marked **Active**. Dates with entries are marked on the calendar.

| Action | Result |
|---|---|
| Type a description and press **Enter** or click **Start** | Start the task at the current minute. If a task is active, close it at that same minute. Clear and refocus the field after saving. |
| Click **Stop** | End the active task now. Time before the next start is a gap. |
| Select today or an earlier date and choose **Add entry** | Enter a description and both times manually. Saving a historical entry leaves the active task untouched. |
| Edit or delete a row | Validate edits before saving. Require confirmation for deletion. Refresh the list, calendar mark, and total after a successful change. |
| Close and reopen | Restore saved work. A task remains active on its start date, but ends at midnight if left running. |

The selected day shows **total worked time**, including elapsed whole minutes on an active task. Future dates are read-only.

**Out of scope (for future specs):** RPM packaging, exports, reports beyond the daily total, reminders, and synchronization.

## Data model

Store entries in `$XDG_DATA_HOME/work-time-tracker/tasks.db`, falling back to `~/.local/share/work-time-tracker/tasks.db`. Use SQLite schema version `1`, recorded in `PRAGMA user_version`.

| `task_entry` field | Meaning |
|---|---|
| `id` | Stable integer primary key, also used to order entries starting in the same minute. |
| `description` | Task text; must contain at least one non-whitespace character. |
| `work_date` | Local calendar date to which the entry belongs. |
| `start_minute` | Minute of that date, from `0` through `1439`. |
| `end_minute` | Unset while active; otherwise from `start_minute` through `1440`. Display `1440` as `24:00`. |

At most one entry may be active. Intervals may touch but cannot overlap; switching twice in the same minute can produce a zero-minute entry. Manual entries cannot extend into the future. Midnight ends the previous day’s task without starting another. Reconcile midnight on startup and while the window is open, including after the desktop resumes from sleep.

## Implementation plan

Paths are relative to `work-time-tracker/`. Java source files live under `src/main/java/worktimetracker/`, with corresponding tests under `src/test/java/worktimetracker/`.

1. **Open the desktop window.** Add `pom.xml`, `WorkTimeTracker.java`, and `DayView.java`. Build a runnable Java 21 Swing application with today selected, an empty task list, and focus in the description field.
2. **Record and restore tasks.** Add `TaskEntry.java`, `TaskRepository.java`, and `TaskService.java`. Create the SQLite database on first use. Connect Enter, Start, and Stop. Close the old task and insert its replacement in one transaction so a failed switch cannot lose the running task.
3. **Navigate and correct the log.** Add `MonthCalendar.java` and `EntryEditor.java`. Connect date selection, manual entry, editing, and confirmed deletion. Apply the same interval validation to every save path.
4. **Keep the day accurate.** Add live daily totals and midnight reconciliation. Verify time-dependent behavior using a controllable clock in `TaskServiceTest.java`; verify persistence and transaction rollback using a temporary database in `TaskRepositoryTest.java`.
5. **Launch from GNOME.** Add `install.sh` and `packaging/work-time-tracker.desktop`. The per-user installer places the runnable application and its SQLite dependency at a stable user-owned location and registers the launcher without root access.

## Acceptance criteria

- [ ] Launching from GNOME opens today’s list with the description field focused. Typing `Review PR` and pressing Enter at 09:00 creates an active row without a dialog.
- [ ] Typing `Team meeting` and pressing Enter at 10:15 ends `Review PR` at 10:15 and starts `Team meeting` at 10:15. Clicking **Start** does the same thing.
- [ ] Stopping at 10:45 and starting another task at 11:00 yields a total of **1 h 50 min** at 11:05: 75 minutes of review, 30 of meeting, and 5 on the active task.
- [ ] Closing and reopening before midnight restores the active row. Reopening the next day shows that task ending at `24:00` on its original date, with no active task today.
- [ ] Adding yesterday’s `14:00–14:30` entry marks yesterday on the calendar and adds 30 minutes to yesterday’s total without affecting today.
- [ ] A blank description, reversed interval, overlap, or future time produces a visible validation message and leaves saved entries unchanged. Adjacent intervals and same-minute switches are accepted.
- [ ] Correcting an entry updates its total immediately. Canceling deletion leaves the row intact; confirming deletion of a date’s last entry clears its calendar mark.
- [ ] If a switch cannot be saved, the previous task remains active, the new description stays available to retry, and the interface reports the failure.

## Decisions

- **Swing with SQLite:** Swing supports the keyboard-first workflow and ships with the JDK. JavaFX’s stylesheet support did not justify distributing additional UI modules for this layout. SQLite supports an atomic task switch without a server.
- **Timestamp on Enter or Start:** Typing is a draft. Pausing to compose a description must not silently end the current task.
- **Explicit Stop and a midnight cap:** Stop records breaks without fake tasks. Closing the window does not imply a break, but forgetting to stop cannot charge time to the following day.
- **Manual backfill:** Today and past dates accept explicit times. Historical corrections never infer a handoff or silently move another task’s boundary.

## What is **not** in this spec

- RPM packaging
- Exports and reports beyond the daily total
- Reminders and synchronization
