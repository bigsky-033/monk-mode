# Changes show before they are saved

In the gym, no tap may wait for the database, and none may get lost. So a change to the Workout or the Routine that is open is on screen at once, and is saved right behind it, in the order of the taps. When it cannot be saved, it stays on screen, the app says so, and tries again while the user goes on. So the screen never differs from the database without the user knowing it.

## Considered options

- **Save first, and then show what the database has.** There would be only one truth, and no rules for the time in between. But after each key press and each tick, the screen would wait for the database, and could show an older value for a moment. And after a failed write, what the user has typed would be gone.

## Consequences

- There is one way to change the Workout or the Routine that is open, and every new screen has to take it. The rule is a function on `Workout` or `Routine`, and the screen calls it through `ShownWorkout` or `ShownRoutine`. Anything else can overwrite training data.
- What is not open, such as a Routine in the list, is changed right in its store. Every store writes through the one `WriteQueue`.
- The app itself tells of every failed write, so no screen needs a message for it. Until the Workout on screen is saved, the date does not change, and changes from elsewhere wait.
- A merge, a deleted Exercise or a new Exercise Type can be saved before a screen knows of it. So the stores make what they get fit to what is saved. A Backup does the same, or an import would refuse it.
- What cannot be read never looks as if there was nothing, and nobody saves, deletes or finishes anything because of it. The app tells the user of it once. `FailedReads.kt` has the rules.
- Undo saves a whole Workout from before. As long as it is offered, its Exercises count as used, and it never overwrites anything newer.
- A change that could not be saved is only in memory. It is lost when Android ends the app before the next try. What is only typed so far, such as a new name, comes back.
