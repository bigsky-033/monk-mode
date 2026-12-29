package com.bigsky033.monkmode.app.theme

import androidx.annotation.StyleRes
import androidx.appcompat.app.AppCompatDelegate
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.Theme

/** The choice in the words of AppCompat, which then answers for the phone when the app asks if it is dark. */
val Theme.nightMode: Int
    get() = when (this) {
        Theme.Light -> AppCompatDelegate.MODE_NIGHT_NO
        Theme.Dark -> AppCompatDelegate.MODE_NIGHT_YES
        Theme.SameAsPhone -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    }

/** What Android 12 and newer show while the app starts. */
@get:StyleRes
val Theme.splashScreen: Int
    get() = when (this) {
        Theme.Light -> R.style.Theme_MonkMode
        Theme.Dark -> R.style.Theme_MonkMode_DarkSplashScreen
        Theme.SameAsPhone -> R.style.Theme_MonkMode_PhoneSplashScreen
    }
