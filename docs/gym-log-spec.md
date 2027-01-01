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
- The name of the file shows the period and the time of the export.
- Settings has one row for it. A tap opens a sheet with the period and the two ways to export. It stays open after sharing, and closes after saving, so that the message that the file is saved can be seen.
- The first date cannot be after the last one, so each of them limits what can be chosen for the other.
- The sheet says at once that a period has no Performed Sets. Nothing can be exported then.
- A Workout in progress is included with the Sets that are ticked so far. A weight that is empty has no unit in the table, either.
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

- the Table Export, which only shows a message
