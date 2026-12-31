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
- Its Target is a number of Sets and a short free text such as `8–10`. Each half can be missing.
- The Target and the Routine Entry's note are copied into the Workout when it starts. Changing or deleting the Routine later does not change them.
- Values come filled in but count only when ticked.

### Changing entries

- No change to the entries of a Workout changes a Routine.
- After a swap, the new entry keeps the Target and the link to the Routine, but not the Routine Entry's note.

### Filling in last time's values

When an Exercise is added to a Workout, also by a swap, look only at earlier dates and take the first match:

1. The latest entry for this Exercise from the same Routine, in the Default Unit.
2. The latest entry for this Exercise in the Default Unit.
3. The latest entry for this Exercise in any unit.
4. Empty rows in the Default Unit: as many as the Target says, or one if there is no Target.

"In the Default Unit" means that every weight in the entry uses the Default Unit of its Part. Entries without weights always match.

Copied: the number of rows, values, units, Set Labels and warm-up marks. Not copied: ticks and notes. If the Exercise is in that Workout twice, the later one is used.

### Finishing

- A finished Workout also has "Save as new Routine", between Edit and Delete.
- Adding an entry to a finished Workout opens it again.
- "Save as new Routine" takes the entries in order. The Target's Set count is the number of Sets that are not Warm-up Sets. It stays empty when there are only Warm-up Sets. The rep range and notes stay empty. The name can be edited right away.

## Exercises tab

### Deleting an Exercise that is used

- The page of every Exercise has "Delete". For one that is used, its entries go with it, with all their Sets and notes, from every Workout and every Routine. The rest of a Workout or a Routine stays as it is.
- A finished Workout that had nothing else and has no note is deleted, too. One in progress stays, even when it is empty then.
- The question says in how many Workouts the Exercise is, how many Sets are deleted, how many Workouts are deleted completely, and in how many Routines it is. What is zero is left out. Every Set counts, also one without a tick.
- It also counts what is only on screen because it could not be saved yet, and what is still saved although the user has already removed it there. So never more is gone than it says. If the numbers have changed when the user confirms, nothing is deleted, and the question shows the new ones.
- An Undo from before still brings back everything else, only without the deleted Exercise.
- When the entry that was open is gone, another one is open, as after a start of the app.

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

### The bird

A small white bird makes the app a bit friendlier. It is a white-headed long-tailed tit (흰머리오목눈이), and is in two places only, so that the app stays clean:

- **On a date without a Workout**, in the empty space below the buttons. On today it is awake, and on every other date it sleeps on its branch.
- **On the message "Workout finished"**, with raised wings, for as long as the message is there.

The bird never gets in the way. It is left out when there is not enough room, such as with the largest text or on a phone on its side. It does not move, it cannot be tapped, and a screen reader skips it. On the message, it may cover a bit of the Workout, as the message itself does, and taps go through it.

## Not in version 1

Charts, body weight tracking, reminders, countdown timers, home screen widgets, sync, accounts, a server, and a monk-mode home screen.

## Known differences between the mockup and this spec

The mockup does not have:

- filling in from a different unit
- the Table Export, which only shows a message
