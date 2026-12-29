package com.bigsky033.monkmode.app

import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhoneClockTest {
    private val zoneBefore = TimeZone.getDefault()

    @AfterTest
    fun restoreZone() = TimeZone.setDefault(zoneBefore)

    @Test
    fun `follows the time zone of the phone`() {
        listOf("Asia/Seoul", "America/New_York").forEach {
            TimeZone.setDefault(TimeZone.getTimeZone(it))

            assertEquals(ZoneId.of(it), PhoneClock.zone)
        }
        assertEquals(ZoneOffset.UTC, PhoneClock.withZone(ZoneOffset.UTC).zone)
    }

    @Test
    fun `tells the time of the phone`() {
        assertTrue(abs(System.currentTimeMillis() - PhoneClock.millis()) < 5_000)
    }
}
