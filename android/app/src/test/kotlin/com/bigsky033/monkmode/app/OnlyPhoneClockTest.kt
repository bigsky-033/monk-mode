package com.bigsky033.monkmode.app

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class OnlyPhoneClockTest {
    private val realTime = listOf(
        """\b[A-Z]\w*\.now\((\)|Zone)""",
        """\bClock\.system""",
        """\bcurrentTimeMillis\(""",
        """\bDate\(\)""",
        """\bCalendar\.getInstance\(\)"""
    ).joinToString("|").toRegex()

    /**
     * In the app, everything else gets a clock. So it has a fixed date in every test, and does not depend on the day or the
     * minute of the run. A test says `LocalDate.now(clock)`, or `LocalDate.now(PhoneClock)` when it runs the whole app.
     */
    @Test
    fun `only the clock of the phone and its test ask for the real time`() {
        val files = listOf("src", "../gymlog-domain/src").flatMap { folder ->
            File(folder).walk().filter { it.extension == "kt" && asksForRealTime(it) }
        }

        assertEquals(setOf("ClockModule.kt", "PhoneClockTest.kt"), files.map { it.name }.toSet())
    }

    private fun asksForRealTime(file: File) = file.readLines()
        .filterNot { line -> listOf("*", "/*", "//").any(line.trimStart()::startsWith) }
        .any { realTime in it }
}
