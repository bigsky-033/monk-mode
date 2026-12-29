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

    /**
     * The Workout on screen, as long as it is not saved. After a failed write, that can take a while. [WorkoutStore]
     * keeps it here for [CatalogStore]: its Exercises are used, but the database does not know that.
     */
    internal val unsavedWorkout = MutableStateFlow<Workout?>(null)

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
        // It would wait for the outer write, which waits for it
        check(currentCoroutineContext()[InsideWrite] == null) {
            "A write cannot start another write"
        }
        return scope
            // Undispatched, so that it takes its place in the queue before the caller goes on
            .async(InsideWrite, CoroutineStart.UNDISPATCHED) {
                turn.withLock { runCatching { write() } }.onFailure { mutableFailure.value = it }
            }
            .await()
    }
}

/** Marks the coroutines that belong to a write. */
private object InsideWrite : CoroutineContext.Element, CoroutineContext.Key<InsideWrite> {
    override val key get() = this
}
