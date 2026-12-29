package com.bigsky033.monkmode.gymlog.data

import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Shows the same [time] until a test changes it. */
class TestClock(var time: LocalDateTime = LocalDateTime.of(2027, 1, 4, 18, 0)) : Clock() {
    override fun instant(): Instant = time.toInstant(ZoneOffset.UTC)

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = error("The app keeps the time zone of its clock")
}
