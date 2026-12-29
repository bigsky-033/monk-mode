# Gym log: version 1 design

How version 1 is built. What it does is in [gym-log-spec.md](gym-log-spec.md). Like the spec, this file covers only what does not exist yet: the work that builds a part also deletes it here. Decisions worth keeping move to [adr/](adr/).

## Shape

The Gradle project is in `android/`. `server/` stays empty in version 1. Two Gradle modules:

| Module | Kind | Contains |
|---|---|---|
| `:gymlog-domain` | Plain Kotlin (JVM) | Model, rules, Backup and Table Export text. No Android dependency, so the compiler keeps it pure and tests run in milliseconds |
| `:app` | Android | Storage, screens, files, settings, wiring |

Packages, under `com.bigsky033.monkmode`:

| Package | Contains |
|---|---|
| `gymlog.domain` | Everything in `:gymlog-domain` |
| `gymlog.data` | Room database, stores, Backup files, settings |
| `gymlog.ui.<screen>` | One package per screen: its ViewModel, UI state and composables |
| `app` | Activity, navigation, theme, dependency injection |

A second monk-mode tool would get its own `<tool>-domain` module and `<tool>` package.

The application ID and namespace are `com.bigsky033.monkmode`, and can never change. The name under the icon is "Monk Mode". The icon is a plain white `M` on the accent blue until the owner wants another.

Libraries: Jetpack Compose with Material 3, Navigation 3, Room 3, Hilt, coroutines and Flow, DataStore for settings, kotlinx.serialization for JSON, AppCompat for the language setting.

## Domain model

Immutable Kotlin data classes. Dates are `java.time.LocalDate`. IDs are random UUID text.

```
Exercise       id, name, aliases, tags (unordered), parts (1 or more), sharedWeight, fixedNote, hidden
Part           name (empty when the Exercise has one Part), type, defaultUnit?
Routine        id, name, entries
RoutineEntry   exerciseId, targetSets?, targetReps, note
Workout        date, finished, note, entries
WorkoutEntry   id, exerciseId, routineId?, targetSets?, targetReps, routineNote, note, sets
WorkoutSet     id, performed, warmUp, label, note, values (one per Part)
PartValues     weight?, unit?, reps?, seconds?, speed?, incline?
```

- Every Exercise has Parts, so a Superset needs no special case in storage, history or export.
- Weight, speed and incline are stored as whole hundredths (`7.5` is `750`). This keeps typed numbers exact.
- Cardio minutes are stored as seconds. The time type uses the same field.
- With `sharedWeight`, each Part stores the same weight and unit, and the screen shows one field.
- The unit is stored next to each weight, also while the weight is empty. See [ADR 0003](adr/0003-sets-keep-their-recorded-unit.md).

### Rules as functions

Changes to a Workout are functions on `Workout` that return a new `Workout`: start from a Routine, add, swap, move and remove entries, edit and tick Sets, switch units, finish. They hold all the rules from the spec, so ViewModels only call them. The same applies to:

| Function | Does |
|---|---|
| `nameKey(text)` | Unicode NFKC, lower case with `Locale.ROOT`, all whitespace removed. Two names are equal when their keys are equal |
| `fillIn(exercise, routineId?, targetSets?, candidates)` | Builds the Sets of a new entry |
| `convert(weight, from, to)` | Exact conversion, 1 lb = 0.45359237 kg. Rounding happens only when switching units |
| `sortHistory(rows, column, order)` | Sorting rules of the history table |
| `encodeBackup` / `decodeBackup` | JSON text to and from the full data. Decoding returns either the data or a specific error |
| `encodeTable` | CSV text |

## Storage

One Room database, `gym-log.db`. Foreign keys are on. Schemas are exported and committed. The schema grows with each ticket. Until the app is first installed on the owner's phone (#20), it stays at version 1 and can change freely. After that, every change needs a migration.

| Table | Columns | Notes |
|---|---|---|
| `exercise` | `id` PK, `shared_weight`, `fixed_note`, `hidden` | |
| `exercise_name` | `name_key` PK, `exercise_id`, `name`, `is_main`, `position` | Main names and Aliases together, so the database enforces uniqueness |
| `exercise_part` | PK (`exercise_id`, `position`), `name`, `type`, `default_unit` | |
| `exercise_tag` | PK (`exercise_id`, `tag`) | |
| `routine` | `id` PK, `name`, `position` | |
| `routine_entry` | `id` PK, `routine_id`, `position`, `exercise_id`, `target_sets`, `target_reps`, `note` | Deleted with its Routine |
| `workout` | `date` PK (ISO text), `finished`, `note`, `changed_at` | See [ADR 0002](adr/0002-one-workout-per-date.md). `changed_at` is set by the store on each edit, and only used to find forgotten Workouts |
| `workout_entry` | `id` PK, `workout_date`, `position`, `exercise_id`, `routine_id`, `target_sets`, `target_reps`, `routine_note`, `note` | Deleted with its Workout. `routine_id` becomes null when the Routine is deleted |
| `workout_set` | `id` PK, `entry_id`, `position`, `performed`, `warm_up`, `label`, `note` | Deleted with its entry |
| `set_value` | PK (`set_id`, `part_position`), `weight`, `unit`, `reps`, `seconds`, `speed`, `incline` | Deleted with its Set |

An Exercise that is still used cannot be deleted (foreign key `RESTRICT`).

### Stores

Screens use these classes and never see Room types:

| Store | Interface |
|---|---|
| `WorkoutStore` | `observe(date)`, `observeDates()`, `observeHistory(exerciseId)`, `fillInCandidates(exerciseId, before)`, `edit(date) { workout -> workout }` |
| `CatalogStore` | `observeAll()`, `observe(id)`, `save(exercise)`, `delete(id)`, `merge(from, into)` |
| `RoutineStore` | `observeAll()`, `observe(id)`, `save(routine)`, `delete(id)`, `reorder(ids)` |
| `GymLogData` | `readAll()`, `replaceAll(data)` for Backup and import |

- `edit` reads, changes and writes one Workout in a single transaction. Returning null deletes it. It returns the Workout as it was before, and undo is `edit(date) { previous }`.
- `replaceAll` is one transaction, so a failed import changes nothing.
- Saving a duplicate name returns an error value that says which Exercise has it.
- These are plain classes without Kotlin interfaces. Tests use the real store on an in-memory database. Add an interface only when a second implementation exists.

### Settings

DataStore holds the theme, the rest timer's start time, the backup folder, the last automatic Backup's time and result, and whether the app has already offered to choose a folder. AppCompat stores the language.

## Screens

- One Activity. It must extend `AppCompatActivity`, because the language setting needs it.
- Each screen has a ViewModel that exposes one `StateFlow` of immutable UI state and functions for user actions. The database is the source of truth.
- **Text fields keep their own text while focused.** They write to the store on each change, but a store update never overwrites a focused field. Otherwise the cursor jumps and Korean input breaks in the middle of a syllable.
- All writes go through one ordered queue in an application-wide coroutine scope. Leaving a screen does not cancel them, and an older value can never be saved after a newer one.
- `java.time.Clock` is injected everywhere the time matters: today, the timer and file names. One shared flow of "today" drives every screen. The check for forgotten Workouts runs when the app comes to the front, never at midnight by itself.
- The rest timer shows the clock minus the stored start time. Nothing runs in the background.
- Colors are the CSS variables at the top of [mockup/gym-log.html](mockup/gym-log.html), each with a light and a dark value. Dynamic color (taking colors from the wallpaper) is off.
- All text is in string resources: `values/` is English, `values-ko/` is Korean. Numbers use the same width digits.

## Backup file

UTF-8 JSON. Example with made-up data:

```json
{
  "format": "monk-mode/gym-log",
  "version": 1,
  "exportedAt": "2030-05-14T19:32:00+09:00",
  "exercises": [
    {
      "id": "6f0c…", "name": "Preacher curl + Hammer curl", "aliases": ["프리처 + 해머"], "tags": ["arms"],
      "parts": [
        { "name": "Preacher curl", "type": "weight_reps", "defaultUnit": "kg" },
        { "name": "Hammer curl", "type": "weight_reps", "defaultUnit": "kg" }
      ],
      "sharedWeight": true, "fixedNote": "", "hidden": false
    }
  ],
  "routines": [
    { "id": "a91d…", "name": "Bench day", "entries": [{ "exerciseId": "6f0c…", "targetSets": 3, "targetReps": "10–12", "note": "" }] }
  ],
  "workouts": [
    {
      "date": "2030-05-14", "finished": true, "note": "",
      "entries": [
        {
          "exerciseId": "6f0c…", "routineId": "a91d…", "targetSets": 3, "targetReps": "10–12", "routineNote": "", "note": "",
          "sets": [
            { "performed": true, "warmUp": false, "label": "", "note": "",
              "values": [{ "weight": 9, "unit": "kg", "reps": 12 }, { "weight": 9, "unit": "kg", "reps": 11 }] }
          ]
        }
      ]
    }
  ]
}
```

- Types: `weight_reps`, `reps`, `time`, `cardio`, `done`. Units: `kg`, `lb`. Value names: `weight`, `unit`, `reps`, `seconds`, `speed`, `incline`. Empty values are left out.
- IDs of entries and Sets are internal and not in the file. Import creates new ones.
- List order is the order on screen.
- Version 1 has all these fields from the start. Until Routines are built, `routines` is an empty list.
- Decoding refuses: another `format`, a higher `version`, invalid JSON, unknown types or units, references to missing Exercises, duplicate names or dates, a wrong number of values, and negative numbers. A `routineId` with no matching Routine becomes null. Unknown fields are ignored.
- Changing the format raises `version`. Decoding old versions stays supported and tested with a saved sample file for each version.

File names, in the phone's local time:

| File | Name |
|---|---|
| Backup | `gym-log-20300514-193200.json` |
| Automatic Backup | `gym-log-auto-20300514-193200.json` |
| Table Export | `gym-log-sets-20300514-193200.csv` |

## Automatic Backup

1. Encode, write a new file, then read it back and decode it.
2. Only after that succeeds, delete the oldest files that match `gym-log-auto-<8 digits>-<6 digits>.json` exactly, keeping 10.
3. On failure, store the result. Try again the next time the app is opened.

The folder comes from Android's folder picker (`ACTION_OPEN_DOCUMENT_TREE`), and access is kept with `takePersistableUriPermission`. Android does not allow choosing the top of the internal storage or the Download folder, so the app suggests a folder inside Documents. Access ends if the folder is moved or deleted, and after a restore on a new phone. Settings then asks to choose again.

The copy made before an import is one file in the app's private storage.

## Table Export file

UTF-8 with a byte order mark (Excel needs it for Korean), comma separated, quoted as in RFC 4180. One row per Part of each Performed Set in the chosen period, oldest first. The date of the Workout decides whether a Set is in the period. The file name contains the first and last date of the period, or `all`.

```
date,routine,exercise,part,set,warm_up,label,weight,unit,reps,seconds,speed_kmh,incline_percent,set_note,entry_note,workout_note,tags
```

- `set` counts all Performed Sets of the entry from 1, warm-ups included. `part` is empty for an Exercise with one Part. `warm_up` is `true` or `false`. `tags` are joined with `;`.
- Text that starts with `=`, `+`, `-` or `@` gets a leading `'`, so a spreadsheet does not run it as a formula.

## Security and privacy

- The manifest asks for no permissions. In particular there is no `INTERNET`, and CI checks the merged manifest for it, because a library could add it.
- Only the main Activity is exported. Sharing uses a `FileProvider` limited to one cache folder.
- Android's own backup: `dataExtractionRules` with `disableIfNoEncryptionCapabilities="true"` for Android 12 and newer, and `fullBackupContent` with `requireFlags="clientSideEncryption"` for older versions. Both include the database files and DataStore. The limit is 25 MB.
- The release key is created by the owner and stays outside the repository, with a copy in the owner's password manager. An app signed with a different key cannot update the installed one. It would have to be uninstalled first, which deletes the data.

## Build

Android 10 (API 29) or newer, compiled for API 37, JDK 21. Versions live in `android/gradle/libs.versions.toml`. Use the newest stable release of everything, with these choices, checked on 2026-12-28:

| Tool | Version | Why it is listed |
|---|---|---|
| Kotlin | 2.4.21 | **Not 2.5.0.** CodeQL supports Kotlin up to 2.4.2x. Move up when CodeQL does |
| Android Gradle Plugin | 9.5.3 | Needs Gradle 9.6.0 or newer |
| Room | 3.0.3 | Room 3, not 2.8. It needs an explicit SQLite driver |
| Navigation 3 | 1.2.2 | |
| Hilt | 2.61 | |
| Kover (coverage) | 0.9.11 | |
| detekt | not used | 1.23 is built for Kotlin 2.0, and 2.0 is still alpha. Add it when 2.0 is stable |

Code checks: Android Lint and Kotlin warnings both fail the build, and Spotless with ktlint checks formatting.

### Licenses

- Libraries that end up in the app must be under Apache 2.0, MIT, BSD, ISC, or in the public domain. CI checks this, also for the libraries they bring along. Anything else needs the owner's approval. Tools and test libraries stay out of the app, so any open source license is fine for them.
- These licenses ask that their text is passed on with the app. The list in Settings does that, and is generated from the libraries that are really in the build.

### Not proven yet

Issues #2 to #5 must prove these. If one fails, use the fallback and record it here.

| Assumption | Fallback |
|---|---|
| Room 3 tests run on the plain JVM with the bundled SQLite driver, including migration tests | Robolectric, then an emulator in CI |
| Kover 0.9.11 works with Android Gradle Plugin 9.5 (its notes confirm 9.0) | JaCoCo |
| The Android Gradle Plugin can be used with Kotlin 2.4.21 | The newest plugin version that can |
| CodeQL can build the project with Kotlin 2.4.21 | Drop CodeQL for Kotlin, keep it for workflows |

## Tests

| What | How |
|---|---|
| Rules, Backup and Table Export text | JUnit in `:gymlog-domain`. Every rule in the spec has a test named after it |
| Stores | Real Room, in memory. Every migration has a test from the second schema version on |
| ViewModels | Real stores, fixed `Clock` |
| Main flows | Compose UI tests on Robolectric: start, log, finish, undo, export, import. In Korean and in English |

Coverage fails the build below 90% of lines or 80% of branches overall, or below 70% of lines in any class. Composables, generated code and dependency injection setup are left out of the numbers.

Test data is made up.

## GitHub

- **Checks on every pushed branch:** commit size (the limit in `CLAUDE.md`), build, unit and UI tests, Android Lint, formatting, coverage, manifest permissions, CodeQL, and known vulnerabilities in new dependencies.
- **Workflows:** `permissions: contents: read` by default, third-party actions pinned to a commit SHA, Gradle wrapper validated.
- **`main`** accepts a commit only after its checks passed on another branch. Force pushes and deletion are blocked. Pull requests are not required.
- **Secret scanning** with push protection is on.
- **Dependabot:** Gradle and GitHub Actions, weekly, grouped. Its pull requests for minor and patch updates merge by themselves when the checks pass, with "rebase and merge". Major updates wait for an agent. Kotlin 2.5 is ignored until CodeQL supports it.
- **Releases:** one per finished step, with the signed APK attached. The owner signs it on their own computer, so CI never holds the key.
