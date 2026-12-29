package com.bigsky033.monkmode.gymlog.domain

import java.math.BigDecimal
import java.math.RoundingMode

private const val DECIMALS = 2
private val Decimal = Regex("([0-9]{0,4})(?:[.,]([0-9]{0,$DECIMALS}))?")
private val Minutes = Regex("([0-9]{0,4})(?:[.,]([0-9]?))?")
private val Whole = Regex("[0-9]{0,4}")

/** Whether [text] is a decimal number, or the beginning of one, such as `7.` or nothing at all. */
fun isDecimalInput(text: CharSequence): Boolean = Decimal.matches(text)

/** Whether [text] is a whole number, or nothing at all. */
fun isWholeInput(text: CharSequence): Boolean = Whole.matches(text)

/** `7.5` and `7,5` are both 750 hundredths, and `7.` is 700. Null when [text] has no digit. */
fun parseHundredths(text: String): Int? {
    val (whole, decimals) = Decimal.matchEntire(text)?.destructured ?: return null
    if (whole.isEmpty() && decimals.isEmpty()) return null
    return (whole + decimals.padEnd(DECIMALS, '0')).toInt()
}

/** The shortest text for a number of hundredths: 750 is `7.5`, and 700 is `7`. */
fun hundredthsText(hundredths: Int): String =
    BigDecimal.valueOf(hundredths.toLong(), DECIMALS).stripTrailingZeros().toPlainString()

/** Whether [text] is a number of minutes with up to one decimal, or the beginning of one. */
fun isMinutesInput(text: CharSequence): Boolean = Minutes.matches(text)

/**
 * The seconds in a number of minutes: `7.5` is 450. Null when [text] has no digit.
 *
 * With one decimal, they are always whole seconds. With two, `7.01` would be 420.6.
 */
fun parseMinutes(text: String): Int? {
    val (whole, tenth) = Minutes.matchEntire(text)?.destructured ?: return null
    if (whole.isEmpty() && tenth.isEmpty()) return null
    return (whole + tenth.ifEmpty { "0" }).toInt() * 6
}

/** The shortest text for the minutes in [seconds]: 450 is `7.5`. It is only rounded when nobody could type it. */
fun minutesText(seconds: Int): String =
    BigDecimal(seconds).divide(BigDecimal(60), DECIMALS, RoundingMode.HALF_UP)
        .stripTrailingZeros().toPlainString()
