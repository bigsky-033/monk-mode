# Offline, and for one person

Monk Mode replaces typing workouts into a chat app. It is for one person, and the gym log is on their phone. There is no server and no account, and the app does not ask for the internet permission. So it works in a gym without a network, and the app itself sends the data nowhere.

The data leaves the phone in only two ways: in the files that the user saves or shares, such as a Backup, and through Android itself, which may copy it into the user's own Google account or onto a new phone. [What Android saves by itself](../releases.md#what-android-saves-by-itself) says more.

## Considered options

- **A server, with sync between devices.** A lost phone would lose nothing, and the log could be read on a computer. But it needs accounts and the internet, somebody has to run it, and two devices can change the same Workout.

## Consequences

- When the phone is lost, only the Backups outside of it are left, and maybe the copy of Android. That one can be missing or a day old, and nobody can look into it. So the app can save a Backup by itself after each Finish, and every version has to read all older ones.
- Nobody can repair the data from outside. So an update must never lose any of it.
- `server/` is empty.
- Version 1 also leaves out charts, body weight, reminders, countdown timers, home screen widgets, and a home screen for several tools.
