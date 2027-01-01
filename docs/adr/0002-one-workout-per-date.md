# One workout per calendar date

A date has at most one Workout, and the date identifies it. Training twice on one day adds to the same Workout. This matches how the log is read back ("what did I do last Monday?") and keeps the calendar and the exports simple.

## Considered options

- **Several sessions per date, each with a start and end time.** This is more precise, but every screen would need to choose between sessions, and nothing in the app uses the time of day.

## Consequences

- Finishing a Workout is not final. To add something later on the same date, the user taps "Edit" first. The Workout is then in progress again.
- Splitting a date into sessions later would need a data migration and a new Backup version.
