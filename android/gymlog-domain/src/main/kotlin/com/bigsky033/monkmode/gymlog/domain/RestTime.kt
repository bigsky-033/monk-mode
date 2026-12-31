package com.bigsky033.monkmode.gymlog.domain

import java.time.Duration
import java.time.Instant

/** Nobody rests that long between two Sets. */
private const val SECONDS_UNTIL_FORGOTTEN = 60 * 60

/**
 * How long a rest has taken that began at [start]. Null when it cannot still be going on: after an hour it was forgotten,
 * and with a [start] in the future, somebody has set the clock back.
 *
 * Both are points in time, so another time zone or daylight saving time makes no difference.
 */
fun restTime(start: Instant, now: Instant): MinutesAndSeconds? {
    // Rounded down, so less than a second before the start is already below zero
    val seconds = Duration.between(start, now).seconds
    if (seconds !in 0 until SECONDS_UNTIL_FORGOTTEN) return null
    return MinutesAndSeconds((seconds / 60).toInt(), (seconds % 60).toInt())
}
