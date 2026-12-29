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
- "Undo" is offered after starting a Workout from a Routine, finishing it, deleting it, or removing a Set or a Workout Entry. It disappears after a few seconds, or at the next change, so it can never remove newer work.
- Speed and incline are typed like weight: up to two decimals, with `,` or `.`.
- "Today" is the phone's local date.

## Calendar tab

- Month view, with weeks starting on Monday and a dot on every date that has a Workout.
- The selected date's Workout is below the calendar.
- While the selected Workout is in progress, the calendar shows one week. Tapping the month name switches between week and month.
- Ways to move around:

| Control | Where | Does |
|---|---|---|
| `‹` `›` | Next to the month name | Month view: one month back or forward. Week view: the same weekday one week back or forward |
| Today | Next to the month name, unless today is already selected | Selects today |
| `←` `→` | Next to the date, unless the Workout is in progress | The previous or next date that has a Workout |
| Swipe | On the Workout | Same as `←` `→` |

- The app opens on today, or on a Workout in progress that was changed in the last 4 hours, for example past midnight. This is decided each time the app comes to the front. Still missing: a finished Workout does not count. Still open, for #10: whether coming back to the app also leaves a date that the user has chosen.
- The date and the **Finish** button stay visible while the Workout scrolls.

What the selected date shows:

| Date | Without a Workout | With a Workout |
|---|---|---|
| Today or past | Routines as buttons, and "Start empty" | In progress: the logging view. Finished: the reading view |
| Future | A message that future dates cannot be logged | Not possible |

## Logging a Workout

### Starting

- Tapping a Routine creates the Workout and adds its Routine Entries in order, filled in as described below.
- Another Routine can be added at any time. Its Exercises go below the existing ones, even if one of them is already there.

### Entries and Sets

- An open entry also shows its Target, the Exercise's Fixed Note, and the Routine Entry's note.
- The Target and the Routine Entry's note are copied into the Workout when it starts. Changing or deleting the Routine later does not change them.
- Set Label, note and delete of a Set are behind a `⋯` menu, and appear in the row only when they exist. The menu offers Set Labels already used for that Exercise.
- Values come filled in but count only when ticked.
- Tapping the Set number marks or unmarks a Warm-up Set. Warm-up Sets show `W`, and the others are numbered from 1.
- "Add set" also copies the Set Label of the row above. The new row is not a Warm-up Set.
- The other Exercise Types can be logged too, by the same rules as weight and reps. Their rows need these values before they can be ticked:

| Exercise Type | Required | Optional |
|---|---|---|
| Reps only | Reps | |
| Time | Seconds | |
| Cardio | Minutes | Speed, incline |
| Just done | | |

### Units

- Each weight has its own unit, so a Superset can combine an lb machine with kg dumbbells. Tapping the unit above a weight column switches only that column.

### Supersets on screen

- With up to three values per Set, a Superset is one row, as in the mockup. The column names are the Part names.
- With more than three values, or with a cardio Part, each Part gets its own line inside the Set: the Part name, then its values. The Set number, `⋯` and tick are shared.

### Changing entries

- Entries can be added, removed, moved up or down, or swapped for another Exercise. None of this changes a Routine.
- Swapping replaces the entry in place, with the new Exercise filled in. If the old entry has ticked Sets, they stay, and the new Exercise is added right below.
- The new entry keeps the Target and the link to the Routine, but not the Routine Entry's note.
- Tapping the name of the open entry shows that Exercise's history.
- Notes can be written for a Set, a Workout Entry, and the whole Workout.

### Filling in last time's values

When an Exercise is added to a Workout, look only at earlier dates and take the first match:

1. The latest entry for this Exercise from the same Routine, in the Default Unit.
2. The latest entry for this Exercise in the Default Unit.
3. The latest entry for this Exercise in any unit.
4. Empty rows in the Default Unit: as many as the Target says, or one if there is no Target.

"In the Default Unit" means that every weight in the entry uses the Default Unit of its Part. Entries without weights always match.

Copied: the number of rows, values, units, Set Labels and warm-up marks. Not copied: ticks and notes. If the Exercise is in that Workout twice, the later one is used.

### Finishing

- **Finish** removes Sets that are not ticked, then entries with no Sets left. It also stops the rest timer, unless another Workout is still in progress.
- If nothing is ticked, Finish does nothing except say so.
- A finished Workout has Edit, Save as new Routine, and Delete. Delete asks first. Edit opens the logging view again.
- Adding an entry to a finished Workout opens it again.
- **Forgotten Workouts:** when the app is opened, an unfinished Workout from an earlier date that has not changed for 4 hours is finished in the same way. One with nothing ticked is deleted. A message says so and offers Undo.
- Training past midnight therefore continues normally.
- An unfinished Workout can be deleted from the menu next to its date.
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
- Search also covers Aliases. An Alias counts as much as the name, also for the order. On the page of an Exercise, only the button of an Alias removes it.
- Tags are free text. Two Tags are the same when they would be the same name. Tapping one filters the list.
- One Tag filters at a time, together with the search. If the search finds something only without the Tag, the app offers to show all. When no Exercise in the list has the Tag any more, all are shown, and the filter does not come back by itself. Creating an Exercise ends the filter, so that the new one is visible.
- On its page, an Exercise can get every Tag of the catalog with one tap, and lose it with another. A new Tag is typed.
- The Fixed Note is saved while it is typed. A name, an Alias and a new Tag are saved with a button, because half of a name must not replace the old one. Closing without the button changes nothing, and a tap next to the sheet does not close it. The sheet for a new Exercise stays open in the same way.
- "Create exercise" is also offered while editing a Routine, if the search has no exact match.
- An Exercise can be renamed. The old name is not kept, unless the user adds it as an Alias.
- A Superset needs a name and a type for each Part. Each Part with a weight has its own Default Unit. If two or more Parts use weight, they can share one weight and unit.
- Renaming an Exercise or adding an Alias cannot take a name or an Alias of another Exercise. If a name belongs to a hidden Exercise, the app offers to show that one again.
- Exercise Types, the Parts of a Superset and the shared weight are fixed once the Exercise is used in any Workout. The one exception is reps only, which can become weight and reps. Its old Sets then show no weight. The app asks first and lets the user choose the Default Unit, because there is no way back. On an unused Exercise, the last unit comes back after a type without a weight.
- A new Default Unit is for entries that are added from then on. The Workout in progress keeps its units.
- An Exercise used in any Workout or Routine can be hidden but not deleted. An unused one can be deleted. An Exercise in a Workout that could not be saved yet counts as used, also for its type. Deleting asks first and cannot be undone. Hiding does not ask: the page stays open and can show the Exercise again. Hidden Exercises disappear from search and lists, but stay in Workouts and Routines that use them.
- **Merge** moves all entries and Routine Entries of one Exercise into another, and then removes the first.
  - Both must have the same number of Parts, the same types, and the same choice about sharing one weight.
  - The name, Aliases and Tags of the removed one are added to the other.
  - The other keeps its Default Unit. The Fixed Notes are joined.
  - It asks first and cannot be undone.

### History of one Exercise

- A table with one row per Performed Set: date, one column per value, and label and note.
- Newest date first, and in the order performed within a date. When sorted by date, each date is shown once.
- Tapping a column header sorts by it, largest first. Tapping again reverses the order. Empty values are always last.
- If the columns do not fit, the table scrolls sideways and the date stays in place.
- Weights show the unit they were recorded in, and are sorted by their real weight. Warm-up Sets are grey.

## Settings tab

- **Backup:** export now, import, backup folder, and the time and result of the last automatic Backup.
- **Table Export.**

## Backup and Table Export

| | Backup | Table Export |
|---|---|---|
| Format | JSON | CSV |
| Contains | All Exercises, Routines and Workouts, also one in progress | Performed Sets of the chosen period. A Superset has one row per Part |
| For | Restoring, or moving to a new phone | AI agents, spreadsheets, sharing |
| Can be imported | Yes | No |

- Both can be saved to a chosen place or sent through Android's share menu.
- **Period of a Table Export:** either everything, or from a first to a last date, both included. "Everything" is preselected each time. Choosing dates starts with the date of the first Workout and today. A period without Performed Sets exports nothing and says so.
- A Backup always contains everything. Importing replaces all data, so a Backup of only one period would delete the rest.
- **Automatic Backup:** the user chooses a folder once. After the first Finish without a folder, the app offers to choose one, and does not ask again. A Backup is saved after each Finish, also when a forgotten Workout is finished automatically. The newest 10 automatic ones are kept, and no other file in the folder is ever touched.
- If saving fails, for example because the folder was deleted, the Workout still finishes and one message is shown. The app tries again quietly each time it is opened, and Settings shows the problem until it is solved.
- **Import** replaces everything. It shows what the file contains and asks first. A file that is damaged, or made by a newer app version, is refused with a clear message, and nothing changes.
- Before importing, the app keeps one copy of the current data. Settings then offers "Restore data from before the import".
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

- an Exercise Type and unit for each Part when creating a Superset, or the layout with one line per Part
- a way to rename an Exercise
- filling in from a different unit
- copying, deleting and reordering Routines
- deleting an unfinished Workout
- merging, hiding, backup, import and export, which only show a message
