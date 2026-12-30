# Gym log: version 1 design

How version 1 is built. What it does is in [gym-log-spec.md](gym-log-spec.md). Like the spec, this file covers only what does not exist yet: the work that builds a part also deletes it here. Decisions worth keeping move to [adr/](adr/).

## Shape

`server/` stays empty in version 1. Still missing from the two modules in `android/`:

| Module | Package under `com.bigsky033.monkmode` | Will contain |
|---|---|---|
| `:gymlog-domain` | `gymlog.domain` | More of the model and the rules, Table Export text |
| `:app` | `gymlog.data` | More tables and stores, automatic Backups |
| `:app` | `gymlog.ui.<screen>` | The ViewModel, UI state and composables of each screen |

A second monk-mode tool would get its own `<tool>-domain` module and `<tool>` package.

## Domain model

Immutable Kotlin data classes. Dates are `java.time.LocalDate`. IDs are random UUID text. `WorkoutEntry` only lacks the fields shown here. The other classes of an Exercise and a Workout are complete.

```
Routine        id, name, entries
RoutineEntry   exerciseId, targetSets?, targetReps, note
WorkoutEntry   routineId?, targetSets?, targetReps, routineNote
```

- Every Exercise has Parts, so a Superset needs no special case in a history or an export. `Exercise.columns` has one column for each value of a Set. The logging and the reading view use it, and a history (#26) can, too. A Table Export (#28) goes through the Parts instead: each one has its own copy of a Shared Weight.
- With `sharedWeight`, each Part with a weight stores the same weight and unit.
- An Original Weight is only for switching back in a Workout in progress. So `finish` clears it, `fillIn` does not take it over (#23), a Backup leaves it out, and neither a history (#26) nor a Table Export shows it.

### Rules as functions

Changes to a Workout are functions on `Workout` that return a new `Workout`. Still missing: start from a Routine. They hold all the rules from the spec, so ViewModels only call them. The same applies to:

| Function | Does |
|---|---|
| `fillIn(exercise, routineId?, targetSets?, candidates)` | Builds the Sets of a new entry. They take the place of the empty Set in `newEntry`, for `add` as well as for `swap` |
| `sortHistory(rows, column, order)` | Sorting rules of the history table. `convert` makes weights in different units comparable |
| `encodeTable` | CSV text |

## Storage

The database schema grows with each ticket. Until the app is first installed on the owner's phone (#20), it stays at version 1 and can change freely. After that, every change needs a migration.

The four tables of an Exercise are complete. The four tables of a Workout exist, and only `workout_entry` lacks the columns shown here.

| Table | Columns | Notes |
|---|---|---|
| `routine` | `id` PK, `name`, `position` | |
| `routine_entry` | `id` PK, `routine_id`, `position`, `exercise_id`, `target_sets`, `target_reps`, `note` | Deleted with its Routine |
| `workout_entry` | `routine_id`, `target_sets`, `target_reps`, `routine_note` | `routine_id` becomes null when the Routine is deleted |

An Exercise in a Routine cannot be deleted, like one in a Workout (foreign key `RESTRICT`). `CatalogStore` looks only at Workouts so far. For Routines (#21), this also means:

- `CatalogStore.merge` has to move the Routine Entries too, in the same transaction, with a query that changes only `exercise_id`. If that is forgotten, the foreign key refuses the merge, and nothing changes.
- A Routine that the screen or an Undo still holds can have the Exercise that a merge has removed. For Workouts, `merge` refuses while one is not saved, and `WorkoutStore.edit` lets a saved entry keep the Exercise it has in the database.

### Stores

Screens use these classes and never see Room types:

| Store | Interface |
|---|---|
| `WorkoutStore` | Still missing: `observeHistory(exerciseId)`, `fillInCandidates(exerciseId, before)` |
| `RoutineStore` | `observeAll()`, `observe(id)`, `save(routine)`, `delete(id)`, `reorder(ids)` |

- An import replaces the whole gym log while screens may still hold the old one. So a store of the gym log remembers `WriteQueue.currentLog` from the moment it was made, and passes it to every `run`. After an import, its writes do nothing. `RoutineStore` has to do the same.
- `GymLogData.replaceAll` has to replace Routines, too. It compares everything it has written with the Backup before the transaction ends, so a `Backup` with Routines makes it fail until it does.
- An empty gym log is never kept as Previous Data. `BackupSummary.isEmpty` and `GymLogData.isEmpty` both have to count Routines, or a gym log with nothing else would be lost.
- These are plain classes without Kotlin interfaces. Tests use the real store on an in-memory database. Add an interface only when a second implementation exists.

### Settings

Still missing in the file of `SettingsStore`: the rest timer's start time, the backup folder, the last automatic Backup's time and result, and whether the app has already offered to choose a folder.

## Screens

- Each screen has a ViewModel that exposes one `StateFlow` of immutable UI state and functions for user actions. The database is the source of truth.
- The Workout on screen changes only through `ShownWorkout`, which shows a change at once and saves it right behind. That includes deleting it and bringing it back.
- What the user can undo on the Workout on screen goes through `replaceWithUndo` of `CalendarViewModel`, and so will starting from a Routine (#22). It shows a `Message`, and Undo is a change back to the earlier Workout. Every other change takes the message away, and so does leaving the screen.
- After an import, `MonkModeApp` makes all screens anew. Whatever outlives a screen and belongs to the gym log has to look at `BackupImports.replacements` itself.
- An import and an export never run at the same time. So far, only `BackupViewModel.isBusy` sees to that. A Table Export (#28) and an automatic Backup (#29) have to look at `BackupImports.step`, too, and an import has to wait for them.
- As long as Undo is offered, the Exercises of the earlier Workout count as used (`WorkoutStore.setForUndo`). So nobody can delete them, merge them into others or change their type, and Undo can always save what it brings back.
- The user goes to another date only through `goTo` of `CalendarViewModel`. It saves the Workout on screen first, and keeps the date while the user is away for a short time.
- After a failed write, the logging view keeps what the user entered. Whatever the user does next writes it again, also when that changes nothing, and so does leaving the screen or coming back to it. Until it is saved, the date does not change, and changes from elsewhere wait. The user hears about every failed write. So the screen never differs from the database without the user knowing it, and new actions there have to keep to this.
- A text field with the focus keeps the user's text, whatever is stored. So a change to a number that comes from somewhere else first takes the focus away.
- Every store writes through the one `WriteQueue` and returns its `Result`. The app itself tells the user about a failed write, so no screen needs a message for it.
- The language is the one exception to the `WriteQueue`. Android 13 and newer keep it themselves, because it is also in the phone's own settings, and on older versions AppCompat keeps it. Neither says whether it was saved, so there is no `Result`.
- `java.time.Clock` is injected everywhere the time matters: today, the timer and file names. Today is decided when the app comes to the front or the user goes to another date, never at midnight by itself.
- The rest timer shows the clock minus the stored start time. Nothing runs in the background.
- Numbers use the same width digits.

## Backup file

`BackupFile` in `:gymlog-domain` describes version 1, and `backup-version-1.json` in its tests is a complete example. Routines are still missing. Until they are built (#21), the list is empty, and an entry has no `routineId` and `targetSets`, and empty texts for the other two:

```json
"routines": [
  { "id": "a91d…", "name": "Bench day", "entries": [{ "exerciseId": "6f0c…", "targetSets": 3, "targetReps": "10–12", "note": "" }] }
]
```

```json
{ "exerciseId": "6f0c…", "routineId": "a91d…", "targetSets": 3, "targetReps": "10–12", "routineNote": "", "note": "", "sets": [] }
```

- Whatever has no value is left out. Texts, lists and marks are always there, also when they are empty.
- List order is the order on screen.
- These fields belong to version 1 from the start, so filling them does not raise `version`.
- Until there are Routines, `decodeBackup` refuses a file with one, or with any of these fields of an entry, as one from a newer version. #21 reads Routines, and #22 the fields of an entry. Then a `routineId` with no matching Routine becomes null.
- The checks of a file stay as strict for Routines: nothing is corrected or left out, and each kind of problem has its own `BackupProblem` with its own message. The question before an import could then also show the number of Routines.
- Changing the format raises `version`. Decoding old versions stays supported and tested with a saved sample file for each version.

File names, in the phone's local time:

| File | Name |
|---|---|
| Automatic Backup | `gym-log-auto-20300514-193200.json` |
| Table Export | `gym-log-sets-20300514-193200.csv` |

## Automatic Backup

It starts after each Finish. When `WorkoutStore.finishForgotten` has finished a Workout, that counts as one, too. When it has only deleted some, nothing was finished, and so no Backup starts.

1. Write a new file, then read it back and decode it. `BackupMaker` makes the text. `ExportFiles.save` writes a text to a file, reads it again, and removes it when it is not complete. It also tells the user how each save went, and at the next start of the app that one was interrupted. That is too much here.
2. Only after that succeeds, delete the oldest files that match `gym-log-auto-<8 digits>-<6 digits>.json` exactly, keeping 10.
3. On failure, store the result. Try again the next time the app is opened.

The folder comes from Android's folder picker (`ACTION_OPEN_DOCUMENT_TREE`), and access is kept with `takePersistableUriPermission`. Android does not allow choosing the top of the internal storage or the Download folder, so the app suggests a folder inside Documents. Access ends if the folder is moved or deleted, and after a restore on a new phone. Settings then asks to choose again.

## Table Export file

UTF-8 with a byte order mark (Excel needs it for Korean), comma separated, quoted as in RFC 4180. One row per Part of each Performed Set in the chosen period, oldest first. The date of the Workout decides whether a Set is in the period. The file name contains the first and last date of the period, or `all`.

```
date,routine,exercise,part,set,warm_up,label,weight,unit,reps,seconds,speed_kmh,incline_percent,set_note,entry_note,workout_note,tags
```

- `ExportFiles` saves and shares any text, and `ExportRow` is the row in Settings for it. `ExportFiles.isSaved` does not say which file it was, but the message "Backup saved" has to know.
- `set` counts all Performed Sets of the entry from 1, warm-ups included. `part` is empty for an Exercise with one Part. `warm_up` is `true` or `false`. `tags` are joined with `;`.
- Text that starts with `=`, `+`, `-` or `@` gets a leading `'`, so a spreadsheet does not run it as a formula.

## Security and privacy

- Android's own backup: `dataExtractionRules` with `disableIfNoEncryptionCapabilities="true"` for Android 12 and newer, and `fullBackupContent` with `requireFlags="clientSideEncryption"` for older versions. Both include the database files and DataStore. The limit is 25 MB. The Previous Data is not included: it is in `noBackupFilesDir`, which Android always leaves out.
- The release key is created by the owner and stays outside the repository, with a copy in the owner's password manager. An app signed with a different key cannot update the installed one. It would have to be uninstalled first, which deletes the data.

## Build

Use the newest stable release of everything, with these choices, checked on 2026-12-28:

| Tool | Version | Why it is listed |
|---|---|---|
| Kotlin | 2.4.21 | **Not 2.5.0.** CodeQL supports Kotlin up to 2.4.2x. Move up when CodeQL does |
| detekt | not used | 1.23 is built for Kotlin 2.0, and 2.0 is still alpha. Add it when 2.0 is stable |

## Tests

| What | How |
|---|---|
| Rules, Backup and Table Export text | JUnit in `:gymlog-domain`. Every rule in the spec has a test named after it |
| Stores | Real Room, in memory. Every migration has a test from the second schema version on, with a file from `createDatabase` |
| ViewModels | Real stores, fixed `Clock` |
| Main flows | Compose UI tests on Robolectric: start, log, finish, undo, export, import. In Korean and in English |

Test data is made up.

## GitHub

- **Releases:** one per finished step, with the signed APK attached. The owner signs it on their own computer, so CI never holds the key.
