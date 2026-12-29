package com.bigsky033.monkmode.gymlog.domain

import java.math.BigDecimal

private const val DECIMALS = 2
private val Decimal = Regex("([0-9]{0,4})(?:[.,]([0-9]{0,$DECIMALS}))?")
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
