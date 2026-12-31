package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Workout
import java.time.Duration
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class RestTimerTest {
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val settings = SettingsStore(InMemorySettings(), writes)
    private val database = inMemoryDatabase()
    private val workouts = WorkoutStore(database, writes, clock)
    private val timer = newTimer()

    /** As after a restart of the app: the new one knows only what is stored. */
    private fun newTimer() = RestTimer(settings, workouts, clock)

    /** Not while a timer that is over still asks for a Workout in progress, which it does after it has said so. */
    @AfterTest
    fun close() = runBlocking {
        writes.run { }
        database.close()
    }

    @Test
    fun `it counts up from zero, and Stop resets it`() = runTest {
        assertEquals("0:00 stopped", shown())

        timer.start().getOrThrow()
        assertEquals("0:00 runs", shown())
        clock.time = clock.time.plusSeconds(83)
        assertEquals("1:23 runs", shown())

        timer.stop().getOrThrow()
        assertEquals("0:00 stopped", shown())
        timer.start().getOrThrow()
        assertEquals("0:00 runs", shown())
    }

    @Test
    fun `the time is right after Android has ended the app`() = runTest {
        timer.start().getOrThrow()

        clock.time = clock.time.plusMinutes(2)

        assertEquals("2:00 runs", shown(newTimer()))
    }

    @Test
    fun `it changes with every full second of the rest`() = runTest {
        timer.start().getOrThrow()
        clock.time = clock.time.plusNanos(300_000_000)
        val changes = changesOnScreen()
        assertEquals(listOf("0:00 runs"), changes)

        pass(Duration.ofMillis(699))
        assertEquals(listOf("0:00 runs"), changes)
        pass(Duration.ofMillis(1))
        assertEquals(listOf("0:00 runs", "0:01 runs"), changes)
        pass(Duration.ofMillis(1_000))
        assertEquals(listOf("0:00 runs", "0:01 runs", "0:02 runs"), changes)
    }

    @Test
    fun `nothing runs while it is stopped`() = runTest {
        val changes = changesOnScreen()
        val before = currentTime

        // It would wait for the next second otherwise
        testScheduler.advanceUntilIdle()

        assertEquals(listOf("0:00 stopped"), changes)
        assertEquals(before, currentTime)
    }

    @Test
    fun `one that was forgotten since yesterday is stopped`() = runTest {
        timer.start().getOrThrow()

        clock.time = clock.time.plusDays(1)

        assertEquals("0:00 stopped", shown(newTimer()))
    }

    @Test
    fun `it stops after an hour, also while somebody looks at it`() = runTest {
        timer.start().getOrThrow()
        clock.time = clock.time.plusMinutes(59).plusSeconds(59)
        val changes = changesOnScreen()

        pass(Duration.ofSeconds(1))

        assertEquals(listOf("59:59 runs", "0:00 stopped"), changes.distinct())
        writes.run { }
        assertNull(settings.restStart.first())
    }

    @Test
    fun `it stops when the clock is set back, and stays stopped when that time comes again`() =
        runTest {
            timer.start().getOrThrow()
            clock.time = clock.time.minusHours(1)
            val changes = changesOnScreen()
            assertEquals(listOf("0:00 stopped"), changes.distinct())
            writes.run { }

            clock.time = clock.time.plusHours(1).plusMinutes(3)

            assertEquals("0:00 stopped", shown(newTimer()))
        }

    @Test
    fun `it stops when the clock is set far ahead, and can start again`() = runTest {
        timer.start().getOrThrow()
        clock.time = clock.time.plusYears(1)
        assertEquals("0:00 stopped", shown())

        timer.start().getOrThrow()
        clock.time = clock.time.plusSeconds(5)

        assertEquals("0:05 runs", shown())
    }

    @Test
    fun `it goes on as long as any Workout is in progress`() = runTest {
        val monday = LocalDate.now(clock)
        workouts.edit(monday) { Workout(monday, finished = true) }.getOrThrow()
        workouts.edit(monday.minusDays(3)) { Workout(monday.minusDays(3)) }.getOrThrow()
        timer.start().getOrThrow()
        clock.time = clock.time.plusMinutes(2)

        timer.stopWhenOver().getOrThrow()
        assertEquals("2:00 runs", shown())

        workouts.edit(monday.minusDays(3)) { null }.getOrThrow()
        timer.stopWhenOver().getOrThrow()
        assertEquals("0:00 stopped", shown())
    }

    @Test
    fun `it also stops after an hour while a Workout is in progress`() = runTest {
        startWorkout()
        timer.start().getOrThrow()

        clock.time = clock.time.plusHours(1)
        timer.stopWhenOver().getOrThrow()

        assertNull(settings.restStart.first())
    }

    @Test
    fun `what has ended goes on only with a Workout, and never instead of a newer rest`() =
        runTest {
            timer.start().getOrThrow()
            clock.time = clock.time.plusMinutes(2)
            val ended = EndedRest()
            timer.stopWhenOver(ended).getOrThrow()
            timer.goOn(ended).getOrThrow()
            assertEquals("0:00 stopped", shown())

            startWorkout()
            timer.goOn(ended).getOrThrow()
            assertEquals("2:00 runs", shown())

            timer.start().getOrThrow()
            timer.goOn(ended).getOrThrow()
            assertEquals("0:00 runs", shown())
        }

    private suspend fun startWorkout() =
        LocalDate.now(clock).let { today -> workouts.edit(today) { Workout(today) }.getOrThrow() }

    private suspend fun shown(timer: RestTimer = this.timer) = text(timer.state.first())

    private fun text(state: RestTimerState) =
        state.time.text + if (state.isRunning) " runs" else " stopped"

    /** Everything that somebody sees who looks at it from now on. */
    private fun TestScope.changesOnScreen(): List<String> {
        val changes = mutableListOf<String>()
        timer.state.onEach { changes += text(it) }.launchIn(backgroundScope)
        runCurrent()
        return changes
    }

    /** Lets the clock and everything that waits go on together. */
    private fun TestScope.pass(time: Duration) {
        clock.time += time
        advanceTimeBy(time.toMillis())
        runCurrent()
    }
}
