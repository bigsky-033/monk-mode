package com.bigsky033.monkmode.gymlog.domain

data class MinutesAndSeconds(val minutes: Int, val seconds: Int) {
    /** As on a stopwatch, such as `12:05`. */
    val text: String get() = "$minutes:${"$seconds".padStart(2, '0')}"
}

/**
 * What a [number] from [PartValues] means, when its text can be mistaken: `12.3` minutes are 12:18 and not 12:30, and
 * `130` seconds are 2:10 and not 1:30. Null for whole minutes, for less than a minute in seconds, and without a time.
 */
fun ValueType.minutesAndSeconds(number: Int): MinutesAndSeconds? {
    val canBeMistaken = when (this) {
        ValueType.Minutes -> number % 60 != 0
        ValueType.Seconds -> number >= 60
        ValueType.Weight, ValueType.Reps, ValueType.Speed, ValueType.Incline -> false
    }
    return if (canBeMistaken) MinutesAndSeconds(number / 60, number % 60) else null
}
