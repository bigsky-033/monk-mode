package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.withRemainingExercises
import com.bigsky033.monkmode.gymlog.domain.withoutExercises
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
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

    private val mutableHasReadFailed = MutableStateFlow(false)

    /**
     * Whether something that follows the database could not read it since the app was started. It stays true, because only
     * a new start helps.
     */
    val hasReadFailed: StateFlow<Boolean> = mutableHasReadFailed.asStateFlow()

    internal fun tellOfFailedRead() {
        mutableHasReadFailed.value = true
    }

    /**
     * [WorkoutStore] and [RoutineStore] keep them here for [CatalogStore]. In one value, so that nobody sees half of one.
     *
     * This is only in memory. What could not be saved is lost when Android ends the app before the next try. The user knows
     * from [failure] that it is not saved.
     */
    internal val unsaved = MutableStateFlow(UnsavedChanges())

    /**
     * Changes [unsaved], unless [log] was replaced meanwhile. No deleted Exercise comes back into it, and no merged one
     * either, but the one that is left.
     */
    internal fun updateUnsaved(log: LogId, change: (UnsavedChanges) -> UnsavedChanges) =
        unsaved.update { if (it.log == log) change(it).withExistingExercises() else it }

    /** The IDs of the deleted Exercises, and again after each deletion. Only what a screen has from before still needs them. */
    internal fun observeDeletedExercises(): Flow<Set<String>> =
        unsaved.map { it.deletedExercises }.distinctUntilChanged()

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

    /**
     * The gym log that is there now. It is another one after [replaceLog]. Every store of the gym log keeps the one from
     * when it was made, and passes it to each [run]. So after an import, a screen from before cannot write into the new one.
     */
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
    /**
     * The Workout on screen. After a failed write, it can take a while until it is saved. There is only one place for it,
     * because the date does not change until then. One that Undo brings back on another date is never here, but in
     * [forUndo].
     */
    val onScreen: UnsavedWorkout? = null,
    /** What Undo would bring back, as long as it is offered. */
    val forUndo: List<Workout> = emptyList(),
    /** By their ID. Those that could not be saved stay here, whichever screen is open. */
    val routines: Map<String, UnsavedRoutine> = emptyMap(),
    /**
     * The IDs of all Exercises that were deleted from this gym log since the app has started. A screen can still have
     * their entries for a moment, and so can an Undo. Whatever is saved from there leaves them out.
     */
    val deletedExercises: Set<String> = emptySet(),
    /**
     * The same for the merged ones, each with the ID of the one that is left. Whatever a Workout or a Routine still has of a
     * removed one goes to that one.
     */
    val mergedExercises: Map<String, String> = emptyMap()
) {
    /** After the Exercise [from] was merged into the one with the ID [into]. */
    fun withMerged(from: String, into: String): UnsavedChanges {
        // The one that is left can be merged, too. Then the others lead to the last one.
        val earlier = mergedExercises.mapValues { (_, left) -> if (left == from) into else left }
        return copy(mergedExercises = earlier + (from to into))
    }

    /** What a [workout] from before is now. Null when nothing is left of it. */
    fun withExistingExercises(workout: Workout): Workout? =
        // In this order, because the one that is left can be deleted later
        workout.withRemainingExercises(mergedExercises).withoutExercises(deletedExercises)

    /** The same for a [routine]. Something is always left of it. */
    fun withExistingExercises(routine: Routine): Routine =
        routine.withRemainingExercises(mergedExercises).withoutExercises(deletedExercises)

    fun withExistingExercises() = copy(
        onScreen = onScreen?.let { unsaved ->
            withExistingExercises(unsaved.workout)?.let { unsaved.copy(workout = it) }
        },
        forUndo = forUndo.mapNotNull(::withExistingExercises),
        routines = routines.mapValues { (_, unsaved) ->
            unsaved.copy(routine = withExistingExercises(unsaved.routine))
        }
    )

    fun isInWorkout(exerciseId: String) =
        (forUndo + listOfNotNull(onScreen?.workout)).any { workout ->
            workout.entries.any { it.exerciseId == exerciseId }
        }

    fun isInRoutine(exerciseId: String) = routines.values.any { unsaved ->
        unsaved.routine.entries.any { it.exerciseId == exerciseId }
    }
}

/** A [workout] that is on screen but not saved yet. Only the [screen] that has it can tell that this is over. */
internal data class UnsavedWorkout(val workout: Workout, val screen: Any)

/**
 * A [routine] that is on screen but not saved yet. Each time the user changes it, there is a new [change], also when the
 * [routine] is the same as before again. It stays the same one when an Exercise in it is deleted or merged.
 */
internal data class UnsavedRoutine(val routine: Routine, val change: Any = Any())

/** Stands for the whole gym log from one import to the next. Two of them are never equal. */
class LogId internal constructor()

/** Marks the coroutines that belong to a write. */
private object InsideWrite : CoroutineContext.Element, CoroutineContext.Key<InsideWrite> {
    override val key get() = this
}
