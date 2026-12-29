# Monk Mode

A personal Android app of discipline tools. The first tool is a gym log. It is in an early stage: for now you can create Exercises and find them again.

## Build and run

You need:

- **JDK 21**
- **The Android SDK.** The easiest way to get it is [Android Studio](https://developer.android.com/studio), which installs it on the first start. Opening the project needs Android Studio Rabbit 2 (2026.2.2) or newer.

### In Android Studio

1. Open the `android/` folder, not the folder above it, and wait until the sync is done.
2. Choose a phone at the top. To create a virtual one, open Device Manager and add a phone with Android 10 or newer.
3. Press Run.

### In a terminal

Tell the build where the Android SDK is. Android Studio shows the place under Settings > Languages & Frameworks > Android SDK. On Linux it is usually:

```sh
export ANDROID_HOME="$HOME/Android/Sdk"
```

Then start a virtual phone or connect a real one with USB debugging turned on, and install and open the app:

```sh
cd android
./gradlew installDebug
"$ANDROID_HOME/platform-tools/adb" shell am start -n com.bigsky033.monkmode/.app.MainActivity
```

The first build takes a few minutes, because it downloads Gradle, the libraries and missing parts of the Android SDK.

## Check your changes

```sh
./gradlew build
```

GitHub runs the same command on every pushed branch. It builds the app and fails when:

- a test fails. Tests need no phone.
- the tests cover too little of the code. `./gradlew :koverHtmlReport` shows which lines are missing.
- Android Lint finds a problem.
- the formatting is off. `./gradlew spotlessApply` fixes it.
- the app asks for a permission. It needs none.
- a library in the app, or one that it brings along, has a license that is not on the list in `android/app/build.gradle.kts`.

## Where things are

| Folder | Contains |
|---|---|
| `android/app` | The Android app |
| `android/gymlog-domain` | The rules of the gym log, in plain Kotlin |
| `docs` | What is planned but not built yet, and why some things are the way they are |

[GLOSSARY.md](GLOSSARY.md) explains the words that the code and the documents use.

## License

[Apache License 2.0](LICENSE)
