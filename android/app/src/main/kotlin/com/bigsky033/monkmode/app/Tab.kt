package com.bigsky033.monkmode.app

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.navigation3.runtime.NavKey
import com.bigsky033.monkmode.R
import kotlinx.serialization.Serializable

/** The tabs of the bottom bar, in the order on screen. */
@Serializable
enum class Tab(@StringRes val label: Int, @DrawableRes val icon: Int) : NavKey {
    Calendar(R.string.tab_calendar, R.drawable.tab_calendar),
    Routines(R.string.tab_routines, R.drawable.tab_routines),
    Exercises(R.string.tab_exercises, R.drawable.tab_exercises),
    Settings(R.string.tab_settings, R.drawable.tab_settings)
}
