# Gym log: version 1 plan

A draft of the tickets. When the owner approves it, each row becomes a GitHub issue with a goal, a description, an end state and a way to verify it, and this file is deleted.

Each ticket is a vertical slice: it goes through storage, rules, screen and tests, and ends with something the owner can see or try. A ticket can start when the tickets it is blocked by are merged.

Every ticket also ends with: CI is green, new text exists in Korean and English, new screens were checked in light and dark mode, and what it built is deleted from the design and, once visible in the app, from the spec.

## Milestone 1: Log a workout

The app can be used in the gym, starting from an empty Workout.

| # | Ticket | Blocked by | Delivers |
|---|---|---|---|
| 1 | Open an app with four tabs | – | The app starts in the emulator with the Sky colors, light and dark, in Korean and English |
| 2 | Check every pull request | 1 | A pull request with a failing test, low coverage, bad formatting or an added permission cannot be merged |
| 3 | Protect the repository | 2 | Branch rules, commit size check, code scanning, secret scanning, Dependabot |
| 4 | Create and find Exercises | 2 | An Exercise can be created and found, also as `레그 프레스` for `레그프레스` |
| 5 | Edit Exercises | 4 | Aliases, Tags with filter, Fixed Note, rename, hide, delete |
| 6 | Log weight and reps | 4 | Start empty today, add an Exercise, change values and tick Sets. Everything survives the app being killed |
| 7 | Log the other Exercise Types | 6 | Reps only, time, cardio and "just done", each with its required values |
| 8 | Finish a Workout | 6 | Finish, reading view, edit again, delete, Undo |
| 9 | Log and read other dates | 8 | Moving between dates, adding a Workout to a past date, finishing forgotten Workouts |
| 10 | Mark warm-ups and add notes | 8 | Warm-up Sets, Set Labels, and notes on Sets, entries and the day |
| 11 | Rearrange a Workout | 8 | Move, remove and swap entries. Ticked Sets survive a swap |
| 12 | Switch between kg and lb | 6 | A unit switch for one Workout, without changing ticked Sets |
| 13 | Log Supersets | 7, 12 | Creating a Superset with typed Parts, logging it on one row or one line per Part |
| 14 | Merge two Exercises | 5, 13 | All history ends up in one Exercise, and the old name still finds it |
| 15 | Choose theme and language | 2 | Both can be changed in Settings and survive a restart |
| 16 | Export a Backup | 5, 10, 13 | The complete data as a JSON file, saved or shared |
| 17 | Import a Backup | 16 | The same data comes back on an empty app. Bad files are refused, and the import can be reversed |
| 18 | Install the app on the phone | 3, 9, 11, 14, 15, 17 | A signed app on the owner's phone, updates that keep the data, and encrypted Google backup. The owner creates the key |

## Milestone 2: Routines

The app replaces the chat app.

| # | Ticket | Blocked by | Delivers |
|---|---|---|---|
| 19 | Create Routines | 18 | Create, edit, copy, reorder and delete Routines with Targets. They are part of the Backup and of merging |
| 20 | Start a Workout from a Routine | 19 | One tap starts it. A second Routine can be added. The Routine never changes |
| 21 | Fill in last time's values | 20 | Rows start with last time's numbers, following the four cases in the spec |
| 22 | Save a Workout as a Routine | 20 | A finished Workout becomes a new Routine |

## Milestone 3: Look back

| # | Ticket | Blocked by | Delivers |
|---|---|---|---|
| 23 | See Workouts on a calendar | 18 | Month and week view with dots, and swiping between Workouts |
| 24 | See the history of one Exercise | 18 | A sortable table that compares kg and lb correctly |

## Milestone 4: Rest timer

| # | Ticket | Blocked by | Delivers |
|---|---|---|---|
| 25 | Time the rest between Sets | 18 | A bar with Start and Stop that stays right when the screen is off |

## Milestone 5: Share and protect the data

| # | Ticket | Blocked by | Delivers |
|---|---|---|---|
| 26 | Export a table | 19 | A CSV for AI agents and spreadsheets |
| 27 | Back up automatically | 18 | A Backup in the chosen folder after each Finish, keeping the newest 10 |
| 28 | Close version 1 | 19–27 | The spec, design and mockup are gone, because everything in them is built |

After the last ticket of each milestone, the owner makes a release with the steps from ticket 18.
