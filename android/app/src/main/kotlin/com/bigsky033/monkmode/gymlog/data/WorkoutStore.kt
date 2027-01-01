package com.bigsky033.monkmode.gymlog.data

import androidx.room3.withWriteTransaction
import com.bigsky033.monkmode.gymlog.domain.HistoryRow
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.distinctLabels
import com.bigsky033.monkmode.gymlog.domain.finishForgotten
import com.bigsky033.monkmode.gymlog.domain.fitsTo
import com.bigsky033.monkmode.gymlog.domain.withFittingValues
import com.bigsky033.monkmode.gymlog.domain.withNewUnitsOf
import com.bigsky033.monkmode.gymlog.domain.withoutExercises
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job

/** A Workout that has not changed for this long is not going on any more. */
private val ForgottenAfter = Duration.ofHours(4)

/**
 * What was trained. A date has at most one Workout.
 *
 * Each screen has a store of its own. After an import, it changes nothing any more, and the screen needs a new one.
 */
class WorkoutStore @Inject constructor(
    private val database: GymLogDatabase,
    private val writes: WriteQueue,
    private val clock: Clock
) {
    private val dao = database.workouts()
    private val log = writes.currentLog

    /** The Workout of [date], and again after each change. Null while there is none. */
    fun observe(date: LocalDate): Flow<Workout?> =
        dao.observe(date.toString()).untilItCanBeRead(writes).map { it?.toWorkout() }

    /**
     * The date to log on now. It is today, or yesterday while its Workout is still going on. So training past midnight
     * stays in the Workout it started in, until that one is finished.
     *
     * An older one in progress is only being corrected. The next tick does not belong there.
     */
    suspend fun currentDate(): LocalDate {
        val now = clock.instant()
        val today = LocalDate.now(clock)
        val goingOn = dao.findInProgress(
            first = today.minusDays(1).toString(),
            last = today.toString(),
            from = (now - ForgottenAfter).toEpochMilli(),
            // A time in the future comes from a clock that was wrong, and must not hold the date for long
            to = now.toEpochMilli()
        )
        return goingOn?.let(LocalDate::parse) ?: today
    }

    /** Whether a Workout is in progress, on any date. Only what is saved counts. */
    suspend fun isAnyInProgress(): Boolean = dao.isAnyInProgress()

    /** Every date that has a Workout, the oldest one first, and again when a Workout comes or goes. */
    fun observeDates(): Flow<List<LocalDate>> =
        dao.observeDates().untilItCanBeRead(writes).distinctUntilChanged()
            .map { it.map(LocalDate::parse) }

    /** The IDs of all Exercises that are in a Workout, the most recently used one first. */
    fun observeRecentExerciseIds(): Flow<List<String>> =
        dao.observeUsedExercises().untilItCanBeRead(writes).map { it.distinct() }

    /**
     * The Set Labels of an Exercise in all Workouts, the latest one first. Without the Workout of [exceptDate], because
     * the one on screen can be newer than what is saved.
     */
    fun observeLabels(exerciseId: String, exceptDate: LocalDate): Flow<List<String>> =
        dao.observeLabels(exerciseId, exceptDate.toString()).untilItCanBeRead(writes)
            .map { it.distinctLabels() }

    /**
     * The history of an Exercise, also from a Workout in progress, and again after each change. The newest date is
     * first, and each date is in the order performed.
     */
    fun observeHistory(exerciseId: String): Flow<List<HistoryRow>> =
        dao.observeHistory(exerciseId).untilItCanBeRead(writes).map { sets ->
            sets.map { (row, values) ->
                HistoryRow(
                    date = LocalDate.parse(row.workoutDate),
                    entryId = row.set.entryId,
                    noteOfEntry = row.entryNote,
                    set = WorkoutSetRows(row.set, values).toSet()
                )
            }
        }

    /**
     * What a new entry with one of these Exercises can start with, when it is added to a Workout: entries from [before]
     * that date, the latest one first, with only their performed Sets.
     *
     * These are not all entries. Of those with the same Exercise, the same Routine and the same units, only the latest one
     * can count as last time.
     */
    suspend fun fillInCandidates(exerciseIds: Set<String>, before: LocalDate): List<WorkoutEntry> =
        dao.findLatest(exerciseIds, before.toString()).map { it.toEntry() }
            .map { entry -> entry.copy(sets = entry.sets.filter { it.performed }) }

    /**
     * Saves what [change] makes of the Workout of [date], and returns the Workout as it was before. Null stands for no
     * Workout, on both sides. So `edit(date) { before }` takes an edit back.
     *
     * An entry that is saved keeps the Exercise it has there. [change] cannot give it another one. An entry of an Exercise
     * that was merged meanwhile gets the one that is left. The entries of one that was deleted are left out, and so are the
     * link to a Routine that was, and the Values that an Exercise does not have any more.
     */
    suspend fun edit(date: LocalDate, change: (Workout?) -> Workout?): Result<Workout?> =
        writes.run(log) {
            database.withWriteTransaction {
                val before = dao.find(date.toString())?.toWorkout()
                val after = change(before)?.let(writes.unsaved.value::withExistingExercises)
                    ?.asSaved(before, database)
                if (after != before) replace(date, after)
                before
            }
        }

    /** Tells each time when [withoutDeletedExercises] may leave out something more. */
    fun observeDeletedExercises(): Flow<Set<String>> = writes.observeDeletedExercises()

    /** What is left of a [workout] from before when an Exercise was deleted meanwhile. Null when nothing is. */
    fun withoutDeletedExercises(workout: Workout): Workout? =
        workout.withoutExercises(writes.unsaved.value.deletedExercises)

    /**
     * Finishes every Workout that the user has forgotten to finish, or deletes it when nothing is ticked. Returns them
     * as they were before. The one [onScreen] is not forgotten, and one with only a note stays as it is.
     *
     * It changes all of them or none. The same is true for [bringBack].
     *
     * It also adds them to those of [setForUndo], because the next write can be there before the screen offers Undo.
     */
    suspend fun finishForgotten(onScreen: LocalDate?): Result<List<Workout>> {
        val screen = currentCoroutineContext().job
        return writes.run(log) {
            val forgotten = database.withWriteTransaction {
                // A change in the future comes from a clock that was wrong. So nobody knows how old it is, and it stays.
                val lastChange = clock.instant() - ForgottenAfter
                dao.findForgotten(LocalDate.now(clock).toString(), lastChange.toEpochMilli())
                    .map { it.toWorkout() }
                    // Also saving it as it is would count as a change
                    .filter { it.date != onScreen && it.finishForgotten() != it }
                    .onEach { replace(it.date, it.finishForgotten()) }
            }
            addForUndo(forgotten, screen)
            forgotten
        }
    }

    /**
     * Brings these Workouts back as they were [before] a change, such as [finishForgotten]. [after] says what the change has
     * made of one. One that is something else by now stays, so that nothing newer is lost. So does one with a number that its
     * Exercise cannot have any more, because its type has changed. Returns the others, which are back.
     *
     * An Exercise can have changed since then, too. When it got a weight, its Sets come back with the unit that was
     * chosen for it. When it was merged, they come back with the one that is left, and when it was deleted, all the others
     * come back. Without its Routine, an entry comes back without the link to it.
     *
     * When it fails, it adds the Workouts to those of [setForUndo], because the next write can be there before the screen
     * offers Undo again.
     */
    suspend fun bringBack(
        before: List<Workout>,
        after: (Workout) -> Workout?
    ): Result<List<Workout>> {
        val screen = currentCoroutineContext().job
        return writes.run(log) {
            runCatching { bringBackUnchanged(before, after) }
                .onFailure { addForUndo(before, screen) }
                .getOrThrow()
        }
    }

    private suspend fun bringBackUnchanged(before: List<Workout>, after: (Workout) -> Workout?) =
        database.withWriteTransaction {
            before.filter {
                val now = dao.find(it.date.toString())?.toWorkout()
                fun Workout.withWhatIsThere() = writes.unsaved.value
                    .withExistingExercises(if (now == null) this else withNewUnitsOf(now))
                // Then nothing newer is saved, so nothing is lost when the one from before takes its place. Values that
                // the Exercise does not have are only from a version up to 0.3, and no change by the user.
                val isUnchanged = now?.asSaved(now, database) ==
                    after(it)?.withWhatIsThere()?.asSaved(now, database)
                val old = it.withWhatIsThere()
                val comesBack = isUnchanged && (old == null || fits(old))
                if (comesBack) replace(it.date, old?.asSaved(now, database))
                comesBack
            }
        }

    private suspend fun fits(workout: Workout) =
        workout.fitsTo(database.exercises().partsIn(workout))

    private suspend fun replace(date: LocalDate, after: Workout?) {
        dao.delete(date.toString())
        if (after != null) insert(after.also { require(it.date == date) })
    }

    /**
     * Tells of a [workout] that is on screen but not saved yet, and with null, that there is none any more. Until then,
     * nobody can merge an Exercise that it has into another one, or give it a type that does not fit its Sets.
     * With such a type it could never be saved. When one was merged a moment before, its entries count for the one that is
     * left. When one is deleted, it is left out of the [workout], and the user was told so.
     *
     * [screen] is what shows it. When another one has a Workout that is not saved yet, null does not end that. It can come
     * late, from a date that is not on screen any more.
     */
    fun setUnsaved(workout: Workout?, screen: Any) {
        writes.updateUnsaved(log) {
            when {
                workout != null -> it.copy(onScreen = UnsavedWorkout(workout, screen))
                it.onScreen?.screen === screen -> it.copy(onScreen = null)
                else -> it
            }
        }
    }

    /**
     * The same for the [workouts] that Undo would bring back. It has to be told before another write can come in
     * between, and to stay until Undo is not offered any more. Then Undo can save what it brings back. Only what was saved a
     * moment before can still be in its way, such as a new type, and [bringBack] looks at that. The user is not told how
     * much of it goes with a deleted Exercise, because it is not there now.
     */
    fun setForUndo(workouts: List<Workout>) {
        writes.updateUnsaved(log) { it.copy(forUndo = workouts) }
    }

    /**
     * Adds the [workouts] to those of [setForUndo], inside a write. When the [screen] that has asked for it is gone, nobody
     * offers Undo, and nobody would take them away again.
     */
    private fun addForUndo(workouts: List<Workout>, screen: Job) {
        writes.updateUnsaved(log) { it.copy(forUndo = it.forUndo + workouts) }
        // After that, because the screen can end at any moment
        if (!screen.isActive) {
            writes.updateUnsaved(log) {
                val gone = workouts.mapNotNull(it::withExistingExercises).toSet()
                it.copy(forUndo = it.forUndo - gone)
            }
        }
    }

    private suspend fun insert(workout: Workout) {
        dao.insert(workout, changedAt = clock.millis())
        // The Workout can be older than the weight of an Exercise, for example when an edit is taken back
        dao.addMissingUnits(date = workout.date.toString())
    }
}

/** Adds the [workout] with everything that belongs to it. */
internal suspend fun WorkoutDao.insert(workout: Workout, changedAt: Long) {
    val date = workout.date.toString()
    val sets = workout.entries.flatMap { it.sets }
    insert(
        WorkoutRow(date, workout.finished, changedAt, workout.note),
        workout.entries.mapIndexed { position, it ->
            it.toRow(date, position)
        },
        workout.entries.flatMap { entry ->
            entry.sets.mapIndexed { position, it -> it.toRow(entry.id, position) }
        },
        sets.flatMap { set ->
            set.values.mapIndexed { position, it -> it.toRow(set.id, position) }
        }
    )
}

/**
 * What the [database] gets of this Workout, when it has [saved] of it now. The screen that it comes from can be a moment
 * behind: a Routine can be deleted by then, and an Exercise can have another type. So whatever saves a Workout of a screen
 * or for Undo goes through this. Only [WorkoutStore.finishForgotten] does without it, because it just takes away from what
 * is saved. A Backup also has what could not be saved yet, so it has to do the same. An import would refuse Values that the
 * Exercise does not have.
 */
internal suspend fun Workout.asSaved(saved: Workout?, database: GymLogDatabase): Workout =
    withExercisesOf(saved, database.exercises())
        .withoutDeletedRoutines(database.routines())
        .let { it.withFittingValues(database.exercises().partsIn(it)) }

/** The Parts of each Exercise in the [workout], by its ID. */
private suspend fun ExerciseDao.partsIn(workout: Workout): Map<String, List<Part>> =
    findParts(workout.entries.map { it.exerciseId }.toSet())
        .groupBy({ it.exerciseId }, { it.toPart() })

/**
 * An entry that is saved keeps the Exercise it has there. Only a merge changes that one. So an entry that still has an
 * Exercise that is gone gets the saved one, and any other difference is a mistake.
 */
private suspend fun Workout.withExercisesOf(saved: Workout?, exercises: ExerciseDao): Workout {
    val exerciseIds = saved?.entries.orEmpty().associate { it.id to it.exerciseId }
    return copy(
        entries = entries.map {
            val exerciseId = exerciseIds[it.id] ?: it.exerciseId
            if (exerciseId != it.exerciseId) {
                val isGone = exercises.find(it.exerciseId) == null
                require(isGone) { "Its values belong to another Exercise" }
            }
            it.copy(exerciseId = exerciseId)
        }
    )
}

/**
 * A Routine can be deleted while a change to the Workout is not saved yet, or while Undo is offered. Then the entries lose
 * their link to it, like those that are saved. With it, the database would refuse the whole Workout.
 */
private suspend fun Workout.withoutDeletedRoutines(routines: RoutineDao): Workout {
    if (entries.all { it.routineId == null }) return this
    val ids = routines.findIds().toSet()
    return copy(
        entries = entries.map { entry ->
            entry.copy(routineId = entry.routineId?.takeIf { it in ids })
        }
    )
}

internal fun WorkoutRows.toWorkout() = Workout(
    date = LocalDate.parse(workout.date),
    entries = entries.sortedBy { it.entry.position }.map { it.toEntry() },
    finished = workout.finished,
    note = workout.note
)

private fun WorkoutEntry.toRow(date: String, position: Int) = WorkoutEntryRow(
    id = id,
    workoutDate = date,
    position = position,
    exerciseId = exerciseId,
    note = note,
    routineId = routineId,
    targetSets = targetSets,
    targetReps = targetReps,
    routineNote = routineNote
)

private fun WorkoutEntryRows.toEntry() = WorkoutEntry(
    id = entry.id,
    exerciseId = entry.exerciseId,
    sets = sets.sortedBy { it.set.position }.map { it.toSet() },
    note = entry.note,
    routineId = entry.routineId,
    targetSets = entry.targetSets,
    targetReps = entry.targetReps,
    routineNote = entry.routineNote
)

private fun WorkoutSet.toRow(entryId: String, position: Int) = WorkoutSetRow(
    id = id,
    entryId = entryId,
    position = position,
    performed = performed,
    warmUp = warmUp,
    label = label,
    note = note
)

private fun WorkoutSetRows.toSet() = WorkoutSet(
    id = set.id,
    values = values.sortedBy { it.partPosition }.map { it.toPartValues() },
    performed = set.performed,
    warmUp = set.warmUp,
    label = set.label,
    note = set.note
)

private fun PartValues.toRow(setId: String, partPosition: Int) = SetValueRow(
    setId = setId,
    partPosition = partPosition,
    weight = weight,
    unit = unit,
    reps = reps,
    seconds = seconds,
    speed = speed,
    incline = incline,
    originalWeight = originalWeight
)

private fun SetValueRow.toPartValues() = PartValues(
    weight = weight,
    unit = unit,
    reps = reps,
    seconds = seconds,
    speed = speed,
    incline = incline,
    originalWeight = originalWeight
)
