package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.MinutesAndSeconds
import com.bigsky033.monkmode.gymlog.domain.restTime
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transformLatest

/** What the Rest Timer shows. While it is stopped, the [time] is zero. */
data class RestTimerState(val time: MinutesAndSeconds, val isRunning: Boolean)

private val Stopped = RestTimerState(MinutesAndSeconds(0, 0), isRunning = false)

/** A rest that has ended although nobody has tapped Stop. So Undo can let it go on. */
class EndedRest {
    internal var start: Instant? = null
}

/**
 * The stopwatch for the rest between two Sets. There is one for the whole app.
 *
 * Only its start is stored, and the time is what the clock says since then. So nothing runs in the background, and the
 * time is right again after Android has ended the app.
 */
class RestTimer @Inject constructor(
    private val settings: SettingsStore,
    private val workouts: WorkoutStore,
    private val clock: Clock
) {
    /** Counts the seconds, but only while it runs and somebody collects this. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: Flow<RestTimerState> = settings.restStart.transformLatest { start ->
        while (start != null) {
            val now = clock.instant()
            val time = restTime(start, now) ?: break
            emit(RestTimerState(time, isRunning = true))
            // Until the next full second
            delay(1_000 - Duration.between(start, now).toMillis() % 1_000)
        }
        emit(Stopped)
        // It must not go on by itself, such as when the clock is set again
        if (start != null) stopWhenOver()
    }

    suspend fun start(): Result<Unit> {
        // When the user has tapped, not when the database is ready
        val now = clock.instant()
        return settings.changeRestStart { now }
    }

    suspend fun stop() = settings.changeRestStart { null }

    /**
     * Stops it when nobody is resting any more: when no Workout is in progress, or when it was forgotten. All changes
     * before this count. From then on, [ended] knows the rest for [goOn].
     */
    suspend fun stopWhenOver(ended: EndedRest = EndedRest()) = settings.changeRestStart { start ->
        start?.takeIf { isResting(it) }.also { if (it == null) ended.start = start }
    }

    /** Takes [stopWhenOver] back when a Workout is in progress again. A rest that was started since then stays. */
    suspend fun goOn(ended: EndedRest) = settings.changeRestStart { start ->
        start ?: ended.start?.takeIf { isResting(it) }
    }

    private suspend fun isResting(start: Instant) =
        workouts.isAnyInProgress() && restTime(start, clock.instant()) != null
}
