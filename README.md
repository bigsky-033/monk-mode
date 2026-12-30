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

A release is the app for a real phone, and it holds the training log. Three rules keep the log safe:

- **Never uninstall Monk Mode.** That deletes the training log. When the phone refuses an update, look at [When something goes wrong](#when-something-goes-wrong).
- **Save a Backup before every update**, in the app under Settings > Backup (JSON) > Save. Then copy the file off the phone, for example to a cloud drive or to your computer.
- **Never lose the key**, and never make a second one. The next part says why.

All commands start in the folder `android/`, and need to know where the Android SDK is. So open a new terminal in the folder of this project, and begin with this:

```sh
cd android
export ANDROID_HOME="$HOME/Android/Sdk"
```

If your SDK is in another place, [In a terminal](#in-a-terminal) says how to find it.

### Create the key

You do this only once, before the very first release.

An Android app is one file, an APK. It is signed with a key that only you have. The phone remembers which key signed the installed app, and accepts an update only with the same one. So nobody else can replace the app and read its data. It also means that without the key, you can never update the app again.

```sh
(
  umask 077 && mkdir ~/monk-mode-key && cd ~/monk-mode-key &&
  openssl rand -hex 16 > password.txt &&
  keytool -genkeypair -keystore key.p12 -storetype PKCS12 -storepass:file password.txt \
    -alias monk-mode -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=Monk Mode"
)
```

You should see a message that ends with `CN=Monk Mode`. The new folder `monk-mode-key` in your home folder now has two files, which only you can read:

| File | What it is |
|---|---|
| `key.p12` | The key |
| `password.txt` | A random password that opens the key. You never have to type it |

- **Do not put your own name into the command.** `CN=Monk Mode` becomes a part of every APK, and everybody can read it there.
- If you see `File exists`, read on here. If not, go to the next part.

`File exists` means that the folder is already there. **Do not delete it**, because it may hold the key of the app on your phone. See whether that key works:

```sh
./gradlew checkReleaseKey
```

- **`BUILD SUCCESSFUL`:** you already have a key that works. Keep it, and go to the next part.
- **`BUILD FAILED`:** read the text under "What went wrong". If it gives you a command with `chmod`, run it, and check again. If not, rename the folder, so that nothing gets lost:

  ```sh
  mv ~/monk-mode-key ~/monk-mode-key-old-$(date +%F-%H%M%S)
  ```

  Then it depends on your phone:

  - **There was never a release on it:** create the key again with the commands above. The first try has probably broken off.
  - **There is a release on it:** get its key back from your password manager, as the next part says for another computer. If it is not there, read [When the key is really lost](#when-the-key-is-really-lost).

### Save the key in your password manager

Do this right away. When the computer breaks, this copy is the only way to update the app.

1. Make a new entry, for example "Monk Mode key".
2. Copy the password into it. This shows it:

   ```sh
   cat ~/monk-mode-key/password.txt
   ```

3. Attach the file `key.p12` to it.
4. Check the copy of the password, because the key is worth nothing without it. Run this command. Then copy the password out of the password manager, paste it, and press Enter:

   ```sh
   [ "$(head -1)" = "$(cat ~/monk-mode-key/password.txt)" ] && echo "The copy is good" || echo "The copy is wrong"
   ```

5. Check the copy of the key. Download the file from the password manager into the folder Downloads, and compare the two:

   ```sh
   cmp ~/Downloads/key.p12 ~/monk-mode-key/key.p12 && echo "The copy is good"
   ```

   Then delete the downloaded file.

If your password manager takes no files, save the key as text instead. This shows it:

```sh
base64 ~/monk-mode-key/key.p12
```

To check that copy, run the next command, paste the text, and press Enter and then Ctrl+D:

```sh
base64 -d | cmp - ~/monk-mode-key/key.p12 && echo "The copy is good"
```

**On another computer**, do not create a new key. Make the folder with `mkdir -m 700 ~/monk-mode-key`, and put both files back into it: `key.p12`, and `password.txt` with nothing but the password. If you have saved the key as text, `base64 -d > ~/monk-mode-key/key.p12` makes the file again. Paste the text in the same way as above.

If you want to keep the folder in another place, set the environment variable `MONK_MODE_KEY` to its path before you make a release. It must be outside of this repository, because the repository is public.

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
