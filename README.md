# Work Time Tracker

Work Time Tracker is a keyboard-first desktop app for tracking your workday on Fedora GNOME. Type what you’re working on and press **Enter** whenever you switch tasks. Entries are stored locally in SQLite.

## Install on Fedora GNOME

You’ll need JDK 21 or newer and Maven. From the repository root, run:

```sh
./install.sh
```

Open **Work Time Tracker** from the GNOME application menu. The installer runs tests, builds the app, and registers the launcher for your user without `sudo`. Run it again to update the app; it preserves your entries.

## Track your workday

- Type a description and press **Enter** or click **Start**. If a task is already active, the switch ends it and starts the next task at the same minute.
- To reuse a description, type the start of one or more words (for example, `rev pr` for `Review release PR`). Use **↑ / ↓** to select a match, **Tab** or a click to fill it in, or **Enter** to start it. **Enter** with no suggestion selected starts what you typed. **Esc** dismisses suggestions.
- Click **Stop** to end the active task when you take a break. Breaks don’t count toward the daily total.
- Select a date in the calendar to see its entries and total. Highlighted dates have saved entries. Use **Add entry**, **Edit**, or **Delete** to correct today’s or a past day’s log. Future dates are read-only.
- Closing the app leaves the current task running. If it’s still active at midnight, it ends at `24:00` on the date it started.

The database is stored at `$XDG_DATA_HOME/work-time-tracker/tasks.db`, or `~/.local/share/work-time-tracker/tasks.db` if `XDG_DATA_HOME` isn’t set to an absolute path.

## Build and run from source

```sh
mvn package
java -jar target/work-time-tracker.jar
```

Maven runs the tests during packaging and copies the runtime dependencies to `target/lib/`. To run only the tests, use `mvn test`.

## License

Work Time Tracker is licensed under the [Apache License, Version 2.0](LICENSE).
