package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Workout
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Runs all writes of the app one after the other, in the order they were asked for. So an older value is never saved
 * after a newer one. Leaving a screen does not cancel a write, because the queue lives as long as the app.
 */
@Singleton
class WriteQueue @Inject constructor() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val turn = Mutex()

    private val mutableFailure = MutableStateFlow<Throwable?>(null)

    /** Why the last write failed, until the user knows of it. The app shows it, whichever screen is open. */
    val failure: StateFlow<Throwable?> = mutableFailure.asStateFlow()

    /** [WorkoutStore] keeps them here for [CatalogStore]. In one value, so that nobody sees half of a change. */
    internal val unsavedWorkouts = MutableStateFlow(UnsavedWorkouts())

    /** The user knows of [failure]. A newer one stays. */
    fun clear(failure: Throwable) {
        mutableFailure.compareAndSet(failure, null)
    }

    /**
     * Waits for the writes before it, and returns what [write] returns, or why it failed. Never throws because of a
     * failed write. The user learns of it through [failure], also when nobody waits for the result.
     *
     * Called inside another [write], it throws, and so that one fails.
     */
    suspend fun <T> run(write: suspend () -> T): Result<T> {
        checkNotInsideWrite()
        return scope
            // Undispatched, so that it takes its place in the queue before the caller goes on
            .async(InsideWrite, CoroutineStart.UNDISPATCHED) {
                turn.withLock { runCatching { write() } }.onFailure { mutableFailure.value = it }
            }
            .await()
    }

    /**
     * Waits for the writes that were asked for before it, and returns what [read] returns. No write runs meanwhile. If it
     * fails, it throws, and [failure] stays as it is, because no change is lost.
     */
    suspend fun <T> read(read: suspend () -> T): T {
        checkNotInsideWrite()
        return turn.withLock { read() }
    }

    /** It would wait for the outer write, which waits for it. */
    private suspend fun checkNotInsideWrite() =
        check(currentCoroutineContext()[InsideWrite] == null) {
            "A write cannot start another write"
        }
}

/**
 * What may still be saved, although the database does not have it. So its Exercises are used, but the database does not
 * know that.
 */
internal data class UnsavedWorkouts(
    /** The Workout on screen. After a failed write, it can take a while until it is saved. */
    val onScreen: Workout? = null,
    /** What Undo would bring back, as long as it is offered. */
    val forUndo: List<Workout> = emptyList()
) {
    fun use(exerciseId: String) = (forUndo + listOfNotNull(onScreen)).any { workout ->
        workout.entries.any { it.exerciseId == exerciseId }
    }
}

/** Marks the coroutines that belong to a write. */
private object InsideWrite : CoroutineContext.Element, CoroutineContext.Key<InsideWrite> {
    override val key get() = this
}
