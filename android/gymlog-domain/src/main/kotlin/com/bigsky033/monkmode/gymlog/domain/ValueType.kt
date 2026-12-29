package com.bigsky033.monkmode.gymlog.domain

/** Knows how the user types and reads a Value that [PartValues] stores as a whole number. */
enum class ValueType(
    /** Whether a Set can only be ticked with it. */
    val isRequired: Boolean = false,
    val hasDecimals: Boolean = false
) {
    Weight(hasDecimals = true),
    Reps(isRequired = true),
    Seconds(isRequired = true),

    /** Stored as seconds, too. */
    Minutes(isRequired = true, hasDecimals = true),

    /** In km/h. */
    Speed(hasDecimals = true),

    /** In percent. */
    Incline(hasDecimals = true);

    /** Whether the user can type [text]. It can also be the beginning of a number, or nothing at all. */
    fun accepts(text: CharSequence): Boolean = when (this) {
        Weight, Speed, Incline -> isDecimalInput(text)
        Minutes -> isMinutesInput(text)
        Reps, Seconds -> isWholeInput(text)
    }

    /** The number for [PartValues]. Null when [text] has none. */
    fun parse(text: String): Int? = when (this) {
        Weight, Speed, Incline -> parseHundredths(text)
        Minutes -> parseMinutes(text)
        Reps, Seconds -> text.toIntOrNull()
    }

    /** How the user reads a [number] from [PartValues]. */
    fun textOf(number: Int): String = when (this) {
        Weight, Speed, Incline -> hundredthsText(number)
        Minutes -> minutesText(number)
        Reps, Seconds -> "$number"
    }
}
