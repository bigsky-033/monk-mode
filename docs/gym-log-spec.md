# Gym log: version 1 spec

**Status: Approved** by the owner on 2026-12-28.

What version 1 does, before the code exists. Capitalised words are defined in [GLOSSARY.md](../GLOSSARY.md). How it is built is in [gym-log-design.md](gym-log-design.md), and the order of work in the GitHub issues.

The approved look is [mockup/gym-log.html](mockup/gym-log.html). Open it in a browser at phone width. Where the mockup and this spec differ, this spec wins. Known differences are listed at the end.

When a part is built, its code and tests become the source of truth, and that part is deleted from this file.

## Goal

Replace typing workouts into a chat app. Logging a normal Set takes one tap, and past training is easy to find. The app works fully offline, for one person, on Android.

## Rules everywhere

- Every change is saved as it is made. If the app is closed during a Workout, nothing is lost.
- What was entered on any screen but not saved yet is still there after Android has ended the app in the background.
- "Undo" is also offered after starting a Workout from a Routine. It disappears after a few seconds, or at the next change, so it can never remove newer work.
- "Today" is the phone's local date.

## Calendar tab

On today or a past date without a Workout, the Routines are there as buttons, above "Start empty".

## Logging a Workout

### Starting

- Tapping a Routine creates the Workout and adds its Routine Entries in order, filled in as described below.
- Another Routine can be added at any time. Its Exercises go below the existing ones, even if one of them is already there.

### Entries and Sets

- An open entry also shows its Target and the Routine Entry's note.
- The Target and the Routine Entry's note are copied into the Workout when it starts. Changing or deleting the Routine later does not change them.
- Values come filled in but count only when ticked.

### Changing entries

- No change to the entries of a Workout changes a Routine.
- After a swap, the new entry keeps the Target and the link to the Routine, but not the Routine Entry's note.
- Tapping the name of the open entry shows that Exercise's history.

### Filling in last time's values

When an Exercise is added to a Workout, also by a swap, look only at earlier dates and take the first match:

1. The latest entry for this Exercise from the same Routine, in the Default Unit.
2. The latest entry for this Exercise in the Default Unit.
3. The latest entry for this Exercise in any unit.
4. Empty rows in the Default Unit: as many as the Target says, or one if there is no Target.

"In the Default Unit" means that every weight in the entry uses the Default Unit of its Part. Entries without weights always match.

Copied: the number of rows, values, units, Set Labels and warm-up marks. Not copied: ticks and notes. If the Exercise is in that Workout twice, the later one is used.

### Finishing

- **Finish** also stops the rest timer, unless another Workout is still in progress. The same is true when a forgotten Workout is finished automatically.
- A finished Workout also has "Save as new Routine", between Edit and Delete.
- Adding an entry to a finished Workout opens it again.
- "Save as new Routine" takes the entries in order. The Target's Set count is the number of Sets that are not Warm-up Sets. The rep range and notes stay empty. The name can be edited right away.

## Rest timer

- A stopwatch in one thin bar at the bottom of a Workout in progress. It has only Start and Stop. There is one timer for the whole app.
- Start counts up from 0:00. Stop resets to 0:00.
- The time stays right when the screen is off or the app is closed. There is no alarm, countdown or notification.

## Routines tab

- Routines are listed in an order the user can change.
- A Routine has a name and an ordered list of Routine Entries. An entry can have a Target and a note.
- The Target is a number of Sets and a short free text such as `8–10` or `30–45`.
- Routines can be created, renamed, copied and deleted. Deleting one asks first and never changes past Workouts.

## Exercises tab

- When choosing an Exercise for a Routine, recently used ones come first, as for a Workout.
- "Create exercise" is also offered while editing a Routine, if the search has no exact match.
- An Exercise used in a Routine can be hidden but not deleted, like one used in a Workout. A hidden one stays in the Routines that use it.
- Merging two Exercises also moves the Routine Entries of the one that goes away.

### History of one Exercise

- A table with one row per Performed Set: date, one column per value, and label and note.
- Newest date first, and in the order performed within a date. When sorted by date, each date is shown once.
- Tapping a column header sorts by it, largest first. Tapping again reverses the order. Empty values are always last.
- If the columns do not fit, the table scrolls sideways and the date stays in place.
- Weights show the unit they were recorded in, and are sorted by their real weight. Warm-up Sets are grey.

## Settings tab

- **Backup:** import, backup folder, and the time and result of the last automatic Backup.
- **Table Export.**

## Backup and Table Export

| | Backup | Table Export |
|---|---|---|
| Format | JSON | CSV |
| Contains | All Exercises, Routines and Workouts, also one in progress | Performed Sets of the chosen period. A Superset has one row per Part |
| For | Restoring, or moving to a new phone | AI agents, spreadsheets, sharing |
| Can be imported | Yes | No |

- A Table Export can be saved to a chosen place or sent through Android's share menu, in the same way as a Backup.
- **Period of a Table Export:** either everything, or from a first to a last date, both included. "Everything" is preselected each time. Choosing dates starts with the date of the first Workout and today. A period without Performed Sets exports nothing and says so.
- A Backup always contains everything. Importing replaces all data, so a Backup of only one period would delete the rest.
- **Automatic Backup:** the user chooses a folder once. After the first Finish without a folder, the app offers to choose one, and does not ask again. A Backup is saved after each Finish, also when a forgotten Workout is finished automatically. The newest 10 automatic ones are kept, and no other file in the folder is ever touched.
- If saving fails, for example because the folder was deleted, the Workout still finishes and one message is shown. The app tries again quietly each time it is opened, and Settings shows the problem until it is solved.
- **Import** replaces everything. It shows what the file contains and asks first. A file that is damaged, or made by a newer app version, is refused with a clear message, and nothing changes.
- **Before the question,** the app reads and checks the whole file. The question shows the number of Exercises and Workouts, the first and the last date, and when the file was made, next to what is in the app now. The user can cancel until the data is being replaced.
- **What is refused:** a file whose content the app could not keep exactly, down to a number with too many decimals. Nothing is corrected or left out. A field that the app does not know is ignored. Until there are Routines, a file with one, or with a Target, counts as one from a newer version. Each reason has its own message, and every message says that nothing has changed.
- **A Backup from the app itself** can always be imported, also an empty one.
- Before importing, the app keeps one copy of the current data, the Previous Data. Settings then offers "Restore data from before the import", with the time of the copy. Without Previous Data, this row is not there.
- **Only what is stored counts.** If the app cannot store the copy and read it back, it imports nothing. An import that fails or is refused leaves the older copy as it is.
- **A second import** replaces the copy. But when the user has changed nothing since the last import, the older copy stays: the data in the app is still in a file, and whoever chose the wrong file first can still go back. Finishing a Forgotten Workout, or deleting it, is no change, because the app does that by itself.
- **When there is an older copy,** the question shows from when it is, how much it has, and whether it stays or will be deleted.
- **A restore** asks, too. The data from before the restore becomes the copy, and the row is called "Undo the restore".
- An empty gym log is never kept as a copy. So if there is a copy, but the app starts with an empty gym log and knows of no import, its database was lost. The copy then stays, and Settings offers it.
- **A change that could not be saved** is part of the copy. After the import, it is gone from the screen. If the import fails, it stays there.
- After an import or a restore, the user stays in Settings, and all other screens start anew.
- If the app is ended before the data is replaced, nothing has changed, and the next start says so. A question that is still open is gone then.
- An import and an export never run at the same time.
- Settings are not part of a Backup.
- Android's own backup to the user's Google account stays on, but only when the phone can encrypt it with the screen lock.

## Look

Clean and friendly: a pale blue background, white rounded cards, and one blue accent color.

- The accent marks what can be tapped and what is done. There are no large areas of strong color and no pictures.
- The rest timer bar gets a soft blue background, only while it runs.
- All text has a contrast of at least 4.5 to 1, in light and dark mode. Touch targets are at least 48dp.
- The text size set on the phone is respected.

## Not in version 1

Charts, body weight tracking, reminders, countdown timers, home screen widgets, sync, accounts, a server, and a monk-mode home screen.

## Known differences between the mockup and this spec

The mockup does not have:

- filling in from a different unit
- copying, deleting and reordering Routines
- backup, import and export, which only show a message
