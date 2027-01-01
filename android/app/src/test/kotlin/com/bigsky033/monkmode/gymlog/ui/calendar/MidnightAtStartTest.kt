package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.data.use
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** The app asks for the time again and again until its first screen is there. Midnight can pass between any two times. */
@OptIn(ExperimentalCoroutinesApi::class)
class MidnightAtStartTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val monday = LocalDate.of(2027, 1, 4)
    private val tuesday = monday.plusDays(1)

    @Test
    fun `the first Workout of the new day is never saved on the day before`() {
        var oldScreens = 0
        atEveryMoment { viewModel, workouts, first ->
            assertContains(listOf(monday, tuesday), first.date)
            assertTrue(first.date <= first.calendar.today)
            if (first.date < first.calendar.today) oldScreens++

            viewModel.startEmpty()

            val started = viewModel.state.filterIsInstance<CalendarState.Logging>().first()
            assertEquals(tuesday, started.date)
            assertEquals(tuesday, started.calendar.today)
            assertNull(workouts.observe(monday).first())
            assertEquals(Workout(tuesday), workouts.observe(tuesday).first())
        }
        // Only when midnight passes right after the app has looked for the date
        assertEquals(1, oldScreens)
    }

    @Test
    fun `a Workout that is going on is on the first screen`() =
        atEveryMoment(goingOn = Workout(monday)) { _, workouts, first ->
            assertEquals(monday, assertIs<CalendarState.Logging>(first).date)
            assertEquals(Workout(monday), workouts.observe(monday).first())
        }

    /** Starts the app once for each time that it asks for the time. That time is the first one after midnight. */
    private fun atEveryMoment(
        goingOn: Workout? = null,
        test: suspend (CalendarViewModel, WorkoutStore, first: CalendarState.OfDate) -> Unit
    ) = runTest {
        var moment = 0
        do {
            val clock = ClockAtMidnight(before = moment)
            val asked = inMemoryDatabase().use { database ->
                val writes = WriteQueue()
                if (goingOn != null) {
                    WorkoutStore(database, writes, TestClock(monday.atTime(23, 50)))
                        .edit(goingOn.date) { goingOn }.getOrThrow()
                }
                val viewModel = newCalendarViewModel(database, writes, clock)
                viewModel.comeToFront().join()
                val first = viewModel.state.filterIsInstance<CalendarState.OfDate>().first()
                val asked = clock.asked.get()
                // Also when it was after the last time
                clock.passMidnight()
                test(viewModel, WorkoutStore(database, writes, clock), first)
                viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
                writes.run { }
                asked
            }
        } while (moment++ < asked)
        assertTrue(moment > 2, "It has asked only $moment times")
    }

    /** It is asked this many times [before] midnight, and then it is the new day. */
    private inner class ClockAtMidnight(before: Int) : Clock() {
        private val left = AtomicInteger(before)
        val asked = AtomicInteger()

        fun passMidnight() = left.set(0)

        override fun instant(): Instant {
            asked.incrementAndGet()
            val isBefore = left.getAndUpdate { maxOf(0, it - 1) } > 0
            val midnight = tuesday.atStartOfDay().toInstant(ZoneOffset.UTC)
            return if (isBefore) midnight.minusMillis(1) else midnight
        }

        override fun getZone(): ZoneId = ZoneOffset.UTC

        override fun withZone(zone: ZoneId): Clock = error("The app keeps the time zone")
    }
}
