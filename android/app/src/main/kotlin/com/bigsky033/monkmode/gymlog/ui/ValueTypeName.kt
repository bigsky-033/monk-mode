package com.bigsky033.monkmode.gymlog.ui

import androidx.annotation.StringRes
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.ValueType

/** Short enough for the name of a column. */
@get:StringRes
val ValueType.shortName: Int
    get() = when (this) {
        ValueType.Weight -> R.string.logging_weight
        ValueType.Reps -> R.string.logging_reps
        ValueType.Seconds -> R.string.logging_seconds
        ValueType.Minutes -> R.string.logging_minutes
        ValueType.Speed -> R.string.logging_speed
        ValueType.Incline -> R.string.logging_incline
    }

/** For a screen reader, so that a [shortName] is clear. */
@get:StringRes
val ValueType.spokenName: Int
    get() = when (this) {
        ValueType.Weight, ValueType.Reps -> shortName
        ValueType.Seconds -> R.string.logging_seconds_spoken
        ValueType.Minutes -> R.string.logging_minutes_spoken
        ValueType.Speed -> R.string.logging_speed_spoken
        ValueType.Incline -> R.string.logging_incline_spoken
    }
