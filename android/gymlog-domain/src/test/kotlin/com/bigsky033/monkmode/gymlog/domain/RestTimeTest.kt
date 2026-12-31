package com.bigsky033.monkmode.gymlog.domain

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RestTimeTest {
    private val start = Instant.parse("2027-01-04T18:00:00.250Z")

    @Test
    fun `it counts full seconds from zero`() {
        assertEquals("0:00", timeAfter(Duration.ZERO))
        assertEquals("0:00", timeAfter(Duration.ofMillis(999)))
        assertEquals("0:01", timeAfter(Duration.ofMillis(1_000)))
        assertEquals("1:05", timeAfter(Duration.ofSeconds(65)))
        assertEquals("12:00", timeAfter(Duration.ofMinutes(12)))
    }

    @Test
    fun `after an hour it was forgotten`() {
        assertEquals("59:59", timeAfter(Duration.ofHours(1).minusMillis(1)))
        assertNull(timeAfter(Duration.ofHours(1)))
        assertNull(timeAfter(Duration.ofDays(1)))
    }

    @Test
    fun `it is never below zero when the clock was set back`() {
        assertNull(timeAfter(Duration.ofMillis(-1)))
        assertNull(timeAfter(Duration.ofMinutes(-2)))
        assertNull(timeAfter(Duration.ofDays(-365)))
    }

    @Test
    fun `it is right when daylight saving time begins or ends meanwhile`() {
        val newYork = ZoneId.of("America/New_York")
        // One minute before 2:00. In March the next hour is left out, and in November it comes twice.
        listOf(3 to 14, 11 to 7).forEach { (month, day) ->
            val before = ZonedDateTime.of(2027, month, day, 1, 59, 0, 0, newYork)
            val after = before.plusMinutes(2)
            assertEquals("2:00", restTime(before.toInstant(), after.toInstant())?.text)
        }
    }

    @Test
    fun `it is right after a flight to another time zone`() {
        val before = ZonedDateTime.of(2027, 1, 4, 18, 0, 0, 0, ZoneId.of("Asia/Seoul"))
        val after = ZonedDateTime.of(2027, 1, 4, 9, 2, 0, 0, ZoneId.of("UTC"))
        assertEquals("2:00", restTime(before.toInstant(), after.toInstant())?.text)
    }

    @Test
    fun `a start that no clock can have shown does no harm`() {
        assertNull(restTime(Instant.ofEpochMilli(Long.MIN_VALUE), start))
        assertNull(restTime(Instant.ofEpochMilli(Long.MAX_VALUE), start))
    }

    private fun timeAfter(time: Duration): String? = restTime(start, start + time)?.text
}
