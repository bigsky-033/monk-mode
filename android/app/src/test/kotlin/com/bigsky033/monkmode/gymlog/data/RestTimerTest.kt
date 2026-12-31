package com.bigsky033.monkmode.gymlog.data

import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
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
    private val timer = newTimer()

    /** As after a restart of the app: the new one knows only what is stored. */
    private fun newTimer() = RestTimer(settings, clock)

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
