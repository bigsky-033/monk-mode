# Releases

A release is the app for a real phone, and it holds the training log. Three rules keep the log safe:

- **Never uninstall Monk Mode.** That deletes the training log. When the phone refuses an update, look at [When something goes wrong](#when-something-goes-wrong).
- **Save a Backup before every update**, in the app under Settings > Backup (JSON) > Save. Then copy the file off the phone, for example to a cloud drive or to your computer.
- **Never lose the key**, and never make a second one. The next part says why.

All commands start in the folder `android/`, and need to know where the Android SDK is. So open a new terminal in the folder of this project, and begin with this:

```sh
cd android
export ANDROID_HOME="$HOME/Android/Sdk"
```

If your SDK is in another place, [Build and run](../README.md#build-and-run) says how to find it.

The first release: [create the key](#create-the-key), [save it](#save-the-key-in-your-password-manager), [make the release](#make-the-release) and [install it](#install-it-with-a-cable). Every later one: [raise the version](#raise-the-version), then make and install it in the same way. If you like, you can also [publish it](#publish-the-release) on GitHub.

## Create the key

You do this only once, before the very first release.

An Android app is one file, an APK. It is signed with a key that only you have. The phone remembers which key signed the installed app, and accepts an update only with the same one. So nobody else can replace the app and read its data. It also means that without the key, you can never update the app again. The key stays on your computer, so only you can make a release, and not GitHub.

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

## Save the key in your password manager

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

## Raise the version

The first release is version 0.1, so skip this part. Every later release needs a higher version, because the phone refuses a lower one.

1. Get the newest code, and make a branch:

   ```sh
   git switch main && git pull --tags && git switch -c raise-version
   ```

2. Open `app/build.gradle.kts` and raise `versionCode` by one. The name of the version follows by itself: `2` becomes version 0.2.
3. Push the change. GitHub takes it into `main` only after its checks, so it goes through the branch first:

   ```sh
   git commit -am "Raise the version" && git push -u origin raise-version
   ```

4. Wait until the checks are green. That takes six to ten minutes. You see them on GitHub under Actions.
5. Put it into `main`, and remove the branch:

   ```sh
   git push origin raise-version:main && git switch main && git pull &&
     git branch -d raise-version && git push origin --delete raise-version
   ```

## Make the release

```sh
git switch main && git pull --tags && ./gradlew makeRelease
```

This runs all checks first, which can take some minutes. At the end, you should see:

```
Version 0.1 is ready for the phone:
  …/android/app/build/release/monk-mode-0.1.apk
It is signed with your key. Everybody can read these two:
  Name: CN=Monk Mode
  SHA-256 fingerprint: 5D:02:B7:…
```

The fingerprint says which key has signed the app. After the first release, save it in your password manager, next to the key. **It must be the same for every release.**

If something is missing, such as the key, or if a file is not committed, the build stops after a few seconds and says what to do. Only the file in `app/build/release/` is for your phone. The other APKs in the `build` folders are not signed, or are the test app.

## Install it with a cable

This is the best way: when something goes wrong, you see the reason. It works the same for the first release and for updates.

Prepare the phone once:

1. In the Settings of the phone, open About phone, and tap Build number seven times. On a Samsung phone, it is under About phone > Software information. Now there is a new entry in the Settings, called Developer options. On some phones, it is under System.
2. Open Developer options, and turn on USB debugging. This lets a computer install apps through the cable. On a Samsung phone, first turn off Security and privacy > Auto Blocker, which stops this.
3. Connect the phone to the computer, and unlock it. When it asks "Allow USB debugging?", tap Allow.

Then, for every release:

1. If the app is already on the phone, save a Backup and copy it off the phone.
2. Install the release:

   ```sh
   "$ANDROID_HOME/platform-tools/adb" install -r app/build/release/monk-mode-*.apk
   ```

   You should see `Success`. With `-r`, the app is replaced and keeps its data.

3. Open the app, and look whether your last Workouts are there.
4. If you like, turn off USB debugging until the next release, and turn Auto Blocker on again.

## Install it with a download

1. [Publish the release](#publish-the-release) first.
2. If the app is already on the phone, save a Backup and copy it off the phone.
3. On a Samsung phone, turn off Security and privacy > Auto Blocker until the app is installed. It stops downloaded apps, too.
4. On the phone, open the [releases](https://github.com/bigsky-033/monk-mode/releases) in the browser, and download the APK. If Chrome says "File might be harmful", tap Download anyway. Then open the file.
5. The first time, the phone says "Permission required". Tap Settings, turn on "Allow from this source" for the browser, go back, and open the APK again. The phone may also warn you about unknown apps. Tap Continue, because you have made this one yourself.
6. Tap Install or Update. An update keeps the data.
7. Google Play Protect may say that it does not know the app. Tap Scan app, or More details > Install without scanning.

Google plans to make this harder: from 2027, phones should only take downloaded apps from [developers it has checked](https://developer.android.com/developer-verification/guides/faq), or after you have changed a setting and waited for a day. The cable will still work.

## Publish the release

You do not have to do this. It is for a phone without a cable, and for other people who want the app. The APK contains no training data, so everybody may download it. This needs the [GitHub CLI](https://cli.github.com/). Put your version into the first line:

```sh
version=0.1
gh release create "v$version" "app/build/release/monk-mode-$version.apk" \
  --title "Monk Mode $version" --generate-notes --target "$(git rev-parse HEAD)"
git fetch --tags
```

You should see the address of the new release. From now on, there is a tag such as `v0.1`, and the build stops when you want to use this version again. Without a tag, nothing reminds you. So begin every later release with [Raise the version](#raise-the-version).

## When something goes wrong

When the phone says only "App not installed", open the APK again, and do not leave the installation before its end. If that does not help, try it with the cable. Then you see one of these reasons:

| Message | What it means, and what to do |
|---|---|
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | The release is signed with another key than the app on the phone. **Do not uninstall the app.** Get the right key from your password manager, and make the release again. To see which key is right, compare the fingerprint |
| `INSTALL_FAILED_VERSION_DOWNGRADE` | The phone has a newer version. [Raise the version](#raise-the-version), and make the release again |
| `INSTALL_PARSE_FAILED_NO_CERTIFICATES` | This APK is not signed. Take the one from `app/build/release/` |
| `no devices/emulators found` | Unlock the phone, and check that USB debugging is on. Some cables can only charge, so try another one |
| `device unauthorized` | Unlock the phone, and tap Allow |
| `more than one device/emulator` | Close the virtual phone, or disconnect the other one |
| `SDK location not found` | This terminal does not know where the Android SDK is. Run the two commands at the start of [Releases](#releases) |
| `keytool: command not found` | The JDK is missing, see [Build and run](../README.md#build-and-run). Then create the key again. [Create the key](#create-the-key) says what to do about `File exists` |
| `[remote rejected]` after `git push` | The checks are not green yet. Wait for them, and run the command again |
| `[rejected]` after `git push` | Somebody else has changed `main`. Run `git fetch && git rebase origin/main && git push -f`, and wait for the checks again |

**Only before the first release:** the phone may still have an old test version that is also called Monk Mode, from the time before the test app had its own name. It has another key, so the phone refuses the first release with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. If you want to keep something, save a Backup in the old version, and copy it off the phone. Then uninstall the old version, and import the Backup into the release.

## When the key is really lost

First look for it: in your password manager, on your other computers, and in folders such as `monk-mode-key-old-…`. Without the key, the only way is to uninstall the app, which deletes everything in it, and to install it again. The order matters:

1. Save a Backup in the app, and copy it to your computer. Open the file there, and look whether your Exercises and Workouts are in it.
2. If the folder `monk-mode-key` is still there, rename it, as described for `File exists` under [Create the key](#create-the-key). Then create a new key, save it in your password manager, raise the version, and make a release.
3. **Save a new Backup right before you uninstall the app**, and copy it to your computer, too. Search in the file for the date of your last Workout, such as `2026-12-31`. What you have logged since the first Backup is only in this one.
4. Uninstall Monk Mode.
5. Install the release, and import the new Backup under Settings > Import backup. Choose the language, the theme and the folder for Automatic Backups again, because they are not part of it.

## What Android saves by itself

Android can copy the training log and the settings into your Google account about once a day. It does this only when backups are turned on in the settings of the phone and the phone has a screen lock, because the lock encrypts the copy.

On a new phone with the same Google account, the data comes back when you install the release, and not already when you set up the phone. The release must be signed with the same key as before. Only the folder for Automatic Backups has to be chosen again, in the app under Settings.

This does not replace your own Backups. You cannot look into the copy, and Android does not say when it fails. It also stops without a word when the training log needs more than 25 MB, which is roughly ten years of training.
