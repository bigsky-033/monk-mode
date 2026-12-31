# Monk Mode

A personal Android app of discipline tools. The first tool is a gym log. It is in an early stage: for now you can create Exercises, and log weight and reps on today.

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
"$ANDROID_HOME/platform-tools/adb" shell am start -n com.bigsky033.monkmode.debug/com.bigsky033.monkmode.app.MainActivity
```

The first build takes a few minutes, because it downloads Gradle, the libraries and missing parts of the Android SDK.

Both ways install an app called **Test Monk Mode** with a gray icon. For Android, it is another app than the real Monk Mode with the blue icon. Both can be on one phone, and each has its own data.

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

It also makes a [release](#releases) with a key that it throws away, to see that this still works.

## Releases

A release is the app for a real phone, and it holds the training log. [docs/releases.md](docs/releases.md) says how to make, install and publish one, and what to do when something goes wrong.

## Where things are

| Folder | Contains |
|---|---|
| `android/app` | The Android app |
| `android/gymlog-domain` | The rules of the gym log, in plain Kotlin |
| `docs` | What is planned but not built yet, and why some things are the way they are |

[GLOSSARY.md](GLOSSARY.md) explains the words that the code and the documents use.

## License

[Apache License 2.0](LICENSE)

These files come from other projects:

| Files | From | License |
|---|---|---|
| `android/gradlew`, `android/gradlew.bat`, `android/gradle/wrapper/gradle-wrapper.jar` | [Gradle](https://github.com/gradle/gradle) | Apache 2.0. Each file contains its notice |
| `android/app/licenses/androidx.datastore.*` | [Protocol Buffers](https://github.com/protocolbuffers/protobuf) | BSD. The copyright line of the license |
| `android/app/licenses/org.jetbrains.kotlin.*` | [ThreeTenBp](https://github.com/ThreeTen/threetenbp) | BSD. The text of the license |
| `android/app/licenses/org.jetbrains.kotlinx.kotlinx-coroutines-*` | [kotlinx.coroutines 1.11.0](https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/license/NOTICE.txt) | Apache 2.0. The notice |
| `android/app/licenses/org.jetbrains.kotlinx.kotlinx-serialization-*` | [kotlinx.serialization 1.13.0](https://github.com/Kotlin/kotlinx.serialization/blob/v1.13.0/license/NOTICE.txt) | Apache 2.0. The notice |
| `android/app/licenses/org.jetbrains.kotlinx.atomicfu-*` | [atomicfu 0.28.0](https://github.com/Kotlin/kotlinx-atomicfu/blob/0.28.0/license/NOTICE.txt) | Apache 2.0. The notice |

### Libraries

The libraries are not in this repository. The build downloads them and packs them into the app, which lists them with their license texts under Settings > Open source licenses. SQLite comes with one of them, and is in the public domain.

A library in the app, also one that another library brings along, must be under Apache 2.0, MIT, BSD or ISC, or in the public domain. If it has several licenses, this counts for each of them. The build fails for every other license, which would need the owner's approval. A library that lets us choose between licenses is named in `android/app/build.gradle.kts`, with the one we take. Tools and test libraries are not in the app, so any open source license is fine for them.

The build also fails when the app contains a file that comes from no library, such as a downloaded jar, because nothing says which license it has.

The build also fails when a library does not contain the text that its license asks to pass on. Then copy the text from the project of the library into `android/app/licenses`.
