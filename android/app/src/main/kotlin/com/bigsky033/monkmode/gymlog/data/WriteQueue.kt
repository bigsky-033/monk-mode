package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.Workout
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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

    /** [WorkoutStore] and [RoutineStore] keep them here for [CatalogStore]. In one value, so that nobody sees half of one. */
    internal val unsaved = MutableStateFlow(UnsavedChanges())

    /** The user knows of [failure]. A newer one stays. */
    fun clear(failure: Throwable) {
        mutableFailure.compareAndSet(failure, null)
    }

    /**
     * Waits for the writes before it, and returns what [write] returns, or why it failed. Never throws because of a
     * failed write. The user learns of it through [failure], also when nobody waits for the result.
     *
     * Called inside another [write], it throws, and so that one fails.
     *
     * [log] is the gym log that the write belongs to, if it is about one. When that log was replaced meanwhile, nothing is
     * written, and the user does not hear about it. The change was for something that is not there any more.
     */
    suspend fun <T> run(log: LogId? = null, write: suspend () -> T): Result<T> {
        checkNotInsideWrite()
        return scope
            // Undispatched, so that it takes its place in the queue before the caller goes on
            .async(InsideWrite, CoroutineStart.UNDISPATCHED) {
                turn.withLock {
                    if (log != null && log != currentLog) {
                        Result.failure(IllegalStateException("The gym log was replaced"))
                    } else {
                        runCatching { write() }.onFailure { mutableFailure.value = it }
                    }
                }
            }
            .await()
    }

    /** The gym log that is there now. It is another one after [replaceLog]. */
    internal val currentLog: LogId get() = unsaved.value.log

    /**
     * Runs [replace], which puts another gym log in the place of this one. It waits for its turn, like a write. From then
     * on, nothing that belongs to the old one can be written, and nothing of it waits to be saved.
     *
     * If [replace] throws, this throws the same, and everything stays as it is. The caller tells the user.
     */
    internal suspend fun <T> replaceLog(replace: suspend () -> T): T {
        checkNotInsideWrite()
        return turn.withLock {
            // Nobody can cancel it halfway
            withContext(NonCancellable + InsideWrite) {
                replace().also { unsaved.value = UnsavedChanges(LogId()) }
            }
        }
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
internal data class UnsavedChanges(
    /** The gym log that they belong to. */
    val log: LogId = LogId(),
    /** The Workout on screen. After a failed write, it can take a while until it is saved. */
    val onScreen: Workout? = null,
    /** What Undo would bring back, as long as it is offered. */
    val forUndo: List<Workout> = emptyList(),
    /** By their ID. Those that could not be saved stay here, whichever screen is open. */
    val routines: Map<String, Routine> = emptyMap()
) {
    fun isInWorkout(exerciseId: String) = (forUndo + listOfNotNull(onScreen)).any { workout ->
        workout.entries.any { it.exerciseId == exerciseId }
    }

    fun isInRoutine(exerciseId: String) = routines.values.any { routine ->
        routine.entries.any { it.exerciseId == exerciseId }
    }
}

/** Stands for the whole gym log from one import to the next. Two of them are never equal. */
class LogId internal constructor()

/** Marks the coroutines that belong to a write. */
private object InsideWrite : CoroutineContext.Element, CoroutineContext.Key<InsideWrite> {
    override val key get() = this
}
