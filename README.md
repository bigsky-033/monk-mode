# Monk Mode

A personal Android app of discipline tools, in Korean and English. The first tool is a gym log that is quick to use between two sets:

- start with a routine, and with the numbers of last time already filled in
- log weight and reps, time, cardio and supersets, and time the rest in between
- find every workout on a calendar, and the history of every exercise
- give an exercise other names and tags, so that it exists only once
- save a backup after every workout, read it back, and export a table for a spreadsheet

The app needs no account, no internet and no permission. Your data is only on the phone, in the files that you save or share, and in the copy that [Android can make](docs/releases.md#what-android-saves-by-itself) in your Google account.

## Build and run

You need JDK 21 and the Android SDK. The easiest way to get the SDK is [Android Studio](https://developer.android.com/studio), Rabbit 2 (2026.2.2) or newer.

**In Android Studio:** open the folder `android/`, wait until the sync is done, choose a phone with Android 10 or newer, and press Run.

**In a terminal:** start a virtual phone, or connect a real one with USB debugging turned on. Android Studio shows the place of your SDK under Settings > Languages & Frameworks > Android SDK.

```sh
export ANDROID_HOME="$HOME/Android/Sdk"
cd android
./gradlew installDebug
"$ANDROID_HOME/platform-tools/adb" shell am start -n com.bigsky033.monkmode.debug/com.bigsky033.monkmode.app.MainActivity
```

Both ways install **Test Monk Mode** with a gray icon. It has its own data, so it can be on the same phone as the real app.

## Check your changes

```sh
./gradlew build
```

It runs the tests, and checks the test coverage, Android Lint, the formatting, the permissions and the licenses of all libraries. When something is wrong, the message says what to do. `./gradlew spotlessApply` repairs the formatting. GitHub runs the same checks on every pushed branch.

## Read more

| Where | What |
|---|---|
| [docs/releases.md](docs/releases.md) | Make a release, and install it on a phone without losing data |
| [GLOSSARY.md](GLOSSARY.md) | The words that the code and the documents use |
| [docs/](docs) | What is planned but not built yet, and [why](docs/adr) some things are the way they are |
| [CLAUDE.md](CLAUDE.md) | How the work on this project is done |

The code is in `android/`: the app in `app`, and the rules of the gym log in plain Kotlin in `gymlog-domain`.

## License

[Apache License 2.0](LICENSE). [docs/third-party.md](docs/third-party.md) lists the files and libraries that come from other projects.
