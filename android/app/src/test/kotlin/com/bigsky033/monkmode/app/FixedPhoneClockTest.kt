package com.bigsky033.monkmode.app

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowSystemClock

@RunWith(RobolectricTestRunner::class)
class FixedPhoneClockTest {
    private val evening = LocalDateTime.of(2030, 5, 14, 19, 0)

    @Test
    fun `every test begins at the same time`() = assertBeginsInTheEvening()

    /** Whichever of the two runs first, the other one does not notice it. */
    @Test
    fun `every test begins at the same time, also after one that has passed midnight`() =
        assertBeginsInTheEvening()

    private fun assertBeginsInTheEvening() {
        assertEquals(evening, LocalDateTime.now(PhoneClock).truncatedTo(ChronoUnit.MINUTES))

        ShadowSystemClock.advanceBy(Duration.ofHours(6))

        assertEquals(LocalDate.of(2030, 5, 15), LocalDate.now(PhoneClock))
    }
}
