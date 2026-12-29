package com.bigsky033.monkmode.gymlog.domain

/** Knows how the user types and reads a Value that [PartValues] stores as a whole number. */
enum class ValueType(
    /** Whether a Set can only be ticked with it. */
    val isRequired: Boolean = false,
    val hasDecimals: Boolean = false
) {
    Weight(hasDecimals = true),
    Reps(isRequired = true);

    /** Whether the user can type [text]. It can also be the beginning of a number, or nothing at all. */
    fun accepts(text: CharSequence): Boolean =
        if (hasDecimals) isDecimalInput(text) else isWholeInput(text)

    /** The number for [PartValues]. Null when [text] has none. */
    fun parse(text: String): Int? = if (hasDecimals) parseHundredths(text) else text.toIntOrNull()

    /** How the user reads a [number] from [PartValues]. */
    fun textOf(number: Int): String = if (hasDecimals) hundredthsText(number) else "$number"
}
