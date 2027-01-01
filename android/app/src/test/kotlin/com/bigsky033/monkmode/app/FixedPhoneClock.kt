package com.bigsky033.monkmode.app

import android.os.SystemClock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/**
 * Takes the place of the [PhoneClock] in all tests with Robolectric, because robolectric.properties names it. So for the
 * whole app, and for a test that asks the [PhoneClock], every test begins on May 14, 2030, at 19:00.
 *
 * With the real date, a test could make its Workouts before midnight and open the screen after it. This date is far away
 * from the real one, so a test that asks for that one by mistake fails on every day.
 *
 * The time goes on only together with the other clocks of Robolectric, which the test moves. So
 * `ShadowSystemClock.advanceBy(Duration.ofHours(6))` leads past midnight, and the next test begins at 19:00 again.
 *
 * Only Material's date picker does not ask the app. It draws a ring around the real date, and no test looks for that.
 */
@Implements(PhoneClock::class)
class FixedPhoneClock {
    @Implementation
    fun instant(): Instant = LocalDateTime.of(2030, 5, 14, 19, 0)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .plusMillis(SystemClock.elapsedRealtime())
}
