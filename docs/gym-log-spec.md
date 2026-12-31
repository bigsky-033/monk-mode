# Gym log: version 1 spec

**Status: Approved** by the owner on 2026-12-28.

What version 1 does, before the code exists. Capitalised words are defined in [GLOSSARY.md](../GLOSSARY.md). How it is built is in [gym-log-design.md](gym-log-design.md), and the order of work in the GitHub issues.

The approved look is [mockup/gym-log.html](mockup/gym-log.html). Open it in a browser at phone width. Where the mockup and this spec differ, this spec wins. Known differences are listed at the end. The bird has a page of its own, [mockup/bird.html](mockup/bird.html).

When a part is built, its code and tests become the source of truth, and that part is deleted from this file.

## Goal

Replace typing workouts into a chat app. Logging a normal Set takes one tap, and past training is easy to find. The app works fully offline, for one person, on Android.

## Rules everywhere

- Every change is saved as it is made. If the app is closed during a Workout, nothing is lost.
- What was entered on any screen but not saved yet is still there after Android has ended the app in the background.
- "Today" is the phone's local date.

## Logging a Workout

### Filling in last time's values

Values come filled in but count only when ticked. When an Exercise is added to a Workout, also with a Routine or by a swap, look only at earlier dates and take the first match:

1. The latest entry for this Exercise from the same Routine, in the Default Unit.
2. The latest entry for this Exercise in the Default Unit.
3. The latest entry for this Exercise in any unit.
4. Empty rows in the Default Unit: as many as the Target says, or one if there is no Target.

"In the Default Unit" means that every weight in the entry uses the Default Unit of its Part. Entries without weights always match.

Copied: the number of rows, values, units, Set Labels and warm-up marks. Not copied: ticks and notes. If the Exercise is in that Workout twice, the later one is used.

- Only Performed Sets count, also in an earlier Workout that is still in progress. An entry without any is passed over, because nothing was done then.
- An empty weight says nothing about the unit. In cases 1 and 2, it gets the Default Unit.
- An Original Weight is not copied. What was done is the weight that was ticked.
- An Exercise that is added alone has no Routine, so case 1 is left out.
- The entry appears together with its rows. When the database is slow, it comes a moment later, but its rows never change by themselves. When the user has finished the Workout or gone to another date by then, nothing is added.

### Finishing

- Adding an entry to a finished Workout opens it again.

## Settings tab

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
- Settings are not part of a Backup.

## Look

Clean and friendly: a pale blue background, white rounded cards, and one blue accent color.

- The accent marks what can be tapped and what is done. There are no large areas of strong color, and no pictures except the bird.
- All text has a contrast of at least 4.5 to 1, in light and dark mode. Touch targets are at least 48dp.
- The text size set on the phone is respected.

## Not in version 1

Charts, body weight tracking, reminders, countdown timers, home screen widgets, sync, accounts, a server, and a monk-mode home screen.

## Known differences between the mockup and this spec

The mockup does not have:

- filling in from a different unit
- the Table Export, which only shows a message
