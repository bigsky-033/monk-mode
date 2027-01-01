# Gym log: version 1 design

How version 1 is built. What it does is in [gym-log-spec.md](gym-log-spec.md). Like the spec, this file covers only what does not exist yet: the work that builds a part also deletes it here. Decisions worth keeping move to [adr/](adr/).

## Shape

`server/` stays empty in version 1. Still missing from the two modules in `android/`:

| Module | Package under `com.bigsky033.monkmode` | Will contain |
|---|---|---|
| `:app` | `gymlog.ui.<screen>` | The ViewModel, UI state and composables of each screen |

A second monk-mode tool would get its own `<tool>-domain` module and `<tool>` package.

## Domain model

Immutable Kotlin data classes. Dates are `java.time.LocalDate`. IDs are random UUID text. All classes are complete.

- `Exercise.columns` has one column for each value of a Set. The logging view, the reading view and the history use it. A Table Export goes through the Parts instead: each one has its own copy of a Shared Weight.
- With `sharedWeight`, each Part with a weight stores the same weight and unit.
- An Original Weight is only for switching back in a Workout in progress. So `finish` clears it, `fillIn` does not take it over, a Backup leaves it out, and neither the history nor a Table Export shows it.

### Rules as functions

Changes to a Workout are functions on `Workout` that return a new `Workout`. They hold all the rules from the spec, so ViewModels only call them.

## Storage

The first release installs schema version 1 on the owner's phone (#20). So the saved schema of a version never changes any more, and every change to the tables is a new version with a migration. Room writes it itself when it only adds tables, or columns without a link to another table, as from 1 to 2 (`autoMigrations`). For a new link, it would copy the table and delete the old one, so the migration from 2 to 3 is written by hand and only adds columns. `MigrationTest` starts with a filled log of the older version, and every new version adds itself there.

All tables and columns exist. The `routine_id` of a `workout_entry` becomes null when the Routine is deleted. So `RoutineStore` never deletes and inserts the row of a Routine to save a change. That would take the Routine away from its Workouts. A Workout that is saved later than its Routine was deleted loses the link, too (`withoutDeletedRoutines`).

### Stores

Screens use stores such as `WorkoutStore`, and never see Room types.

- An import replaces the whole gym log while screens may still hold the old one. So a store of the gym log remembers `WriteQueue.currentLog` from the moment it was made, and passes it to every `run`. After an import, its writes do nothing.
- `GymLogData.replaceAll` compares everything it has written with the Backup before the transaction ends. So a new part of a `Backup` makes it fail until that part is written, too.
- When the database cannot read something, that never looks as if there was nothing, and nobody saves, deletes or finishes anything because of it. Every `Flow` of a store goes through `untilItCanBeRead`, which asks again after a moment. Even when that works, Room may not tell of changes any more, so `NotReadDialog` asks the user once to start the app anew. A write reads inside itself, and then fails as a whole. Whoever asks only once uses `readOrNull`, and decides what the user sees: a new entry comes with empty Sets, and the Calendar stays on its date and says so.
- These are plain classes without Kotlin interfaces. Tests use the real store on an in-memory database. Add an interface only when a second implementation exists.

## Screens

- Each screen has a ViewModel that exposes one `StateFlow` of immutable UI state and functions for user actions. The database is the source of truth.
- The Workout on screen changes only through `ShownWorkout`, and the Routine only through `ShownRoutine`. Both show a change at once and save it right behind. For a Workout, that includes deleting it and bringing it back.
- A new entry comes together with its numbers. So whatever adds one goes through `fillIn` of `CalendarViewModel`, which first asks the store for the entries of last time (`fillInCandidates`).
- A change to a Routine that could not be saved stays in the `WriteQueue`, also when the user leaves its page. `RoutineStore.observeAll()` has it, but `observe(id)` only has what is saved. The Calendar uses the first one.
- What the user can undo on the Workout on screen goes through `replaceWithUndo` of `CalendarViewModel`. It shows a `Message`, and Undo is a change back to the earlier Workout. After starting from a Routine, that takes the whole Workout away. Every other change takes the message away, and so does leaving the screen. What the database answers late never takes the place of a newer Undo. It waits until that one has ended (`sayLate`), and until a Workout has started, because a Routine has an Undo of its own.
- After a slow move, another date can be on screen when the user taps Undo. Nobody would save that Workout again there. So Undo then goes through `bringBack`, as for Forgotten Workouts: it never overwrites anything newer, and is offered again when it could not be saved. Such a Workout is never the unsaved one of `setUnsaved`, only one of those of `setForUndo`. When the screen ends before the answer, the store keeps nothing for Undo. After starting from a Routine, there is nothing to bring back, and `replaceWithUndo` only deletes the new one again. The user can also be back on that date, and change something before the screen has what came back. Then their change is newer and stays, and they are told (`tellOfLostUndo`).
- After an import, `MonkModeApp` makes all screens anew. Whatever outlives a screen and belongs to the gym log has to look at `BackupImports.replacements` itself.
- An import and an export never run at the same time. For what the user starts in Settings, `ExportByHand.isBusy` sees to that. An Automatic Backup and a Table Export also go through `BackupImports.withoutImport`: they wait for an import, and an import waits for them.
- As long as Undo is offered, the Exercises of the earlier Workout count as used (`WorkoutStore.setForUndo`). So nobody can merge them into others, and their type can only change as it can for every used Exercise, by getting a weight. Undo can then save what it brings back. It leaves out an Exercise that was deleted meanwhile. A new type can still be saved a moment before Undo is offered. When a number or a tick would be lost with it, the Workout stays as it is, and the user is told.
- A merge can be saved a moment before the screen knows of it. So the `WriteQueue` remembers every merge, as it does for deleted Exercises, until the app ends or until an import. Both stores give the entries of the removed Exercise to the one that is left, also in `WorkoutStore.bringBack`. The screen shows that only with the next answer of the database, and must not do it by itself: it would save what it has, also over something newer.
- A list can also have an Exercise for a moment with its old type. So everything that saves a Workout from a screen or from an Undo goes through `asSaved`, which leaves out the Values that the Exercise does not have any more. An import would refuse them. `WorkoutStore.finishForgotten` does without it, because it only takes away from what is saved. A Backup does the same with what is not saved yet, and with what versions up to 0.3 have saved. They could also save a finished Workout with an open Set, which an import refuses, too. In a Backup, it is in progress again. So an import accepts every Backup of the same version, and `AnyOrderTest` makes some in random orders to prove it.
- The user goes to another date only through `goTo` of `CalendarViewModel`. It saves the Workout on screen first, and keeps the date while the user is away for a short time.
- After a failed write, the logging view keeps what the user entered. Whatever the user does next writes it again, also when that changes nothing, and so does leaving the screen or coming back to it. Until it is saved, the date does not change, and changes from elsewhere wait. The user hears about every failed write. So the screen never differs from the database without the user knowing it, and new actions there have to keep to this.
- Until it is saved, that Workout counts as unsaved (`WorkoutStore.setUnsaved`): its Exercises are used, and a Backup has it. There is only one place for it, which is enough because the date does not change meanwhile. Only the `ShownWorkout` that it comes from can end this, because the answer to a save can come when another date is on screen already.
- A text field with the focus keeps the user's text, whatever is stored. So a change to a number that comes from somewhere else first takes the focus away.
- Every store writes through the one `WriteQueue` and returns its `Result`. The app itself tells the user about a failed write, so no screen needs a message for it.
- The language is the one exception to the `WriteQueue`. Android 13 and newer keep it themselves, because it is also in the phone's own settings, and on older versions AppCompat keeps it. Neither says whether it was saved, so there is no `Result`.
- `java.time.Clock` is injected everywhere the time matters: today and file names. Today is decided when the app comes to the front or the user goes to another date, never at midnight by itself.
- Numbers use the same width digits.

## Backup file

`BackupFile` in `:gymlog-domain` describes version 1, and `backup-version-1.json` in its tests is a complete example. `backup-version-1-routines.json` has the Routines, `backup-version-1-weight-time.json` the Exercise Type weight and time, and `backup-version-1-from-routine.json` a Workout from a Routine.

- Whatever has no value is left out. Texts, lists and marks are always there, also when they are empty.
- List order is the order on screen.
- A `routineId` with no matching Routine becomes null. Nothing else is corrected or left out, and each kind of problem has its own `BackupProblem` with its own message.
- Changing the format raises `version`. Only one more name for an Exercise Type does not: an older app refuses the file because of the unknown type, and changes nothing. Decoding old versions stays supported and tested with a saved sample file for each version.

## Build

Use the newest stable release of everything, with these choices, checked on 2026-12-28:

| Tool | Version | Why it is listed |
|---|---|---|
| Kotlin | 2.4.21 | **Not 2.5.0.** CodeQL supports Kotlin up to 2.4.2x. Move up when CodeQL does |
| detekt | not used | 1.23 is built for Kotlin 2.0, and 2.0 is still alpha. Add it when 2.0 is stable |

## Tests

| What | How |
|---|---|
| Rules, and the text of files | JUnit in `:gymlog-domain`. Every rule in the spec has a test named after it |
| Stores | Real Room, in memory. Every migration has a test from the second schema version on, with a file from `createDatabase` |
| ViewModels | Real stores, fixed `Clock` |
| Main flows | Compose UI tests on Robolectric: start, log, finish, undo, export, import. In Korean and in English |

Test data is made up. No test depends on the date of the run: the whole app has a fixed one from `FixedPhoneClock`, and everything smaller gets a `TestClock`.

## GitHub

- **Releases:** one per finished step, with the signed APK attached.
