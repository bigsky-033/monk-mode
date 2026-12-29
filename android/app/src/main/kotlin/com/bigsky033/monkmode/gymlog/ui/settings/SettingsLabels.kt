package com.bigsky033.monkmode.gymlog.ui.settings

import androidx.annotation.StringRes
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.Theme

@get:StringRes
val Theme.label: Int
    get() = when (this) {
        Theme.Light -> R.string.theme_light
        Theme.Dark -> R.string.theme_dark
        Theme.SameAsPhone -> R.string.settings_same_as_phone
    }
