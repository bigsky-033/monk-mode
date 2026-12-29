package com.bigsky033.monkmode.gymlog.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NumberTextTest {
    @Test
    fun `a point and a comma are the same`() {
        assertEquals(750, parseHundredths("7.5"))
        assertEquals(750, parseHundredths("7,5"))
        assertEquals(705, parseHundredths("7,05"))
    }

    @Test
    fun `a number can be read while it is typed`() {
        val typed = listOf("1", "12", "12.", "12.2", "12.25")

        assertEquals(listOf(100, 1200, 1200, 1220, 1225), typed.map(::parseHundredths))
        assertTrue(typed.all(::isDecimalInput))
    }

    @Test
    fun `a number can start with the decimal point`() {
        assertEquals(50, parseHundredths(".5"))
        assertEquals(0, parseHundredths("0"))
    }

    @Test
    fun `without a digit there is no number`() {
        listOf("", ".", ",").forEach {
            assertTrue(isDecimalInput(it))
            assertNull(parseHundredths(it))
        }
    }

    @Test
    fun `only a number with up to four digits and two decimals can be typed`() {
        assertTrue(isDecimalInput("9999.99"))
        listOf("12345", "7.555", "7..", "7.5.", "7.5,", "-7", "7 5", "7e2", "kg").forEach {
            assertFalse(isDecimalInput(it), it)
            assertNull(parseHundredths(it), it)
        }

        assertTrue(isWholeInput("") && isWholeInput("9999"))
        listOf("12345", "8.", "8,5", "-8", "x").forEach { assertFalse(isWholeInput(it), it) }
    }

    @Test
    fun `a number is shown without needless zeros`() {
        assertEquals(
            listOf("0", "0.5", "7", "7.05", "7.5", "100", "9999.99"),
            listOf(0, 50, 700, 705, 750, 10_000, 999_999).map(::hundredthsText)
        )
    }

    @Test
    fun `reading what is shown gives the same number`() {
        (0..999_999 step 7).forEach { assertEquals(it, parseHundredths(hundredthsText(it))) }
    }

    @Test
    fun `minutes are read as seconds, also while they are typed`() {
        val typed = listOf("1", "12", "12.", "12.5", "12,5", ".5", "0", "9999.9")

        assertEquals(listOf(60, 720, 720, 750, 750, 30, 0, 599_994), typed.map(::parseMinutes))
        assertTrue(typed.all(::isMinutesInput))
    }

    @Test
    fun `only minutes with up to four digits and one decimal can be typed`() {
        listOf("12345", "7.55", "7..", "7:30", "-7", "x").forEach {
            assertFalse(isMinutesInput(it), it)
            assertNull(parseMinutes(it), it)
        }
        listOf("", ".", ",").forEach {
            assertTrue(isMinutesInput(it))
            assertNull(parseMinutes(it))
        }
    }

    @Test
    fun `minutes come back exactly as typed`() {
        (0..9_999).forEach { whole ->
            (0..9).forEach { tenth ->
                val typed = if (tenth == 0) "$whole" else "$whole.$tenth"
                assertEquals(typed, minutesText(parseMinutes(typed)!!))
            }
        }
    }

    @Test
    fun `seconds that nobody can type as minutes are rounded`() {
        assertEquals(listOf("1.67", "0.02"), listOf(100, 1).map(::minutesText))
    }
}
