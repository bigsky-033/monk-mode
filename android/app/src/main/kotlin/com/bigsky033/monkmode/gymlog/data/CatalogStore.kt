package com.bigsky033.monkmode.gymlog.data

import androidx.room3.withWriteTransaction
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.ExerciseUse
import com.bigsky033.monkmode.gymlog.domain.MergeProblem
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.isSuperset
import com.bigsky033.monkmode.gymlog.domain.mergeProblem
import com.bigsky033.monkmode.gymlog.domain.mergeWith
import com.bigsky033.monkmode.gymlog.domain.nameKey
import com.bigsky033.monkmode.gymlog.domain.useOfExercise
import com.bigsky033.monkmode.gymlog.domain.withoutExercises
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The Exercises the user has created. As with a [WorkoutStore], a screen needs a new one after an import. */
class CatalogStore @Inject constructor(
    private val database: GymLogDatabase,
    private val writes: WriteQueue
) {
    private val dao = database.exercises()
    private val log = writes.currentLog

    /** Also the hidden ones, in no particular order. */
    fun observeAll(): Flow<List<Exercise>> = dao.observeAll().untilItCanBeRead(writes).map { all ->
        all.map { it.toExercise() }
    }

    /** Whether a Workout uses the Exercise with this [id]. One that may still be saved counts, too. */
    fun observeIsInWorkout(id: String): Flow<Boolean> {
        val saved = dao.observeIsInWorkout(id).untilItCanBeRead(writes)
        return combine(saved, writes.unsaved) { isSaved, unsaved ->
            isSaved || unsaved.isInWorkout(id)
        }
    }

    /** The same for a Routine. */
    fun observeIsInRoutine(id: String): Flow<Boolean> {
        val saved = dao.observeIsInRoutine(id).untilItCanBeRead(writes)
        return combine(saved, writes.unsaved) { isSaved, unsaved ->
            isSaved || unsaved.isInRoutine(id)
        }
    }

    /**
     * What is deleted together with the Exercise with this [id], and again after each change. Whatever could not be saved
     * yet counts, too.
     */
    fun observeUse(id: String): Flow<ExerciseUse> = combine(
        database.workouts().observeWith(id).untilItCanBeRead(writes),
        database.routines().observeWith(id).untilItCanBeRead(writes),
        writes.unsaved
    ) { workouts, routines, unsaved ->
        unsaved.useOf(id, workouts, routines)
    }.distinctUntilChanged()

    private fun UnsavedChanges.useOf(
        id: String,
        savedWorkouts: List<WorkoutRows>,
        savedRoutines: List<RoutineRows>
    ) = useOfExercise(
        id,
        workouts = savedWorkouts.map { it.toWorkout() } + listOfNotNull(onScreen?.workout),
        routines = savedRoutines.map { it.toRoutine() } + routines.values.map { it.routine }
    )

    private suspend fun isInWorkout(id: String) =
        dao.isInWorkout(id) || writes.unsaved.value.isInWorkout(id)

    /** Adds a new [exercise], unless one of its names is taken. */
    suspend fun save(exercise: Exercise): Result<SaveResult> = writes.run(log) {
        database.withWriteTransaction {
            unlessNameTaken(exercise) { dao.insert(exercise) }
        }
    }

    /**
     * Saves what [change] makes of the Exercise with this [id], unless one of its names is taken. [change] gets the
     * Exercise as it is saved. So of several quick edits, none takes back another.
     *
     * Once a Workout uses the Exercise, its Parts and its Shared Weight are fixed. Only the Default Units can change, and
     * the type of an only Part as [ExerciseType.canBecome] allows. A Routine has no values, so it fixes nothing.
     */
    suspend fun edit(id: String, change: (Exercise) -> Exercise): Result<SaveResult> =
        writes.run(log) {
            database.withWriteTransaction {
                val before = get(id)
                val after = change(before).also { require(it.id == id) }
                if (after == before) return@withWriteTransaction SaveResult.Saved
                if (isInWorkout(id)) {
                    require(before.canBecomeWhileUsed(after)) { "Its Parts are fixed" }
                }
                unlessNameTaken(after) {
                    update(after)
                    database.workouts().addMissingUnits(exerciseId = id)
                }
            }
        }

    /**
     * Deletes the Exercise with this [id] and all its entries, in Workouts and in Routines. A finished Workout that had
     * nothing else and has no note goes, too. It does all of this or nothing, and nothing else changes.
     *
     * [confirmed] is what the user has agreed to lose. If [observeUse] would tell something else by now, nothing is
     * deleted. Returns whether the Exercise is gone.
     */
    suspend fun delete(id: String, confirmed: ExerciseUse = ExerciseUse()): Result<Boolean> =
        writes.run(log) {
            val isGone = database.withWriteTransaction {
                val workouts = database.workouts().findWith(id)
                val routines = database.routines().findWith(id)
                val isConfirmed = writes.unsaved.value.useOf(id, workouts, routines) == confirmed
                if (isConfirmed) {
                    workouts.map { it.toWorkout() }
                        .filter { it.withoutExercises(setOf(id)) == null }
                        .forEach { database.workouts().delete(it.date.toString()) }
                    database.workouts().deleteEntriesOf(id)
                    database.routines().deleteEntriesOf(id)
                    dao.delete(id)
                }
                isConfirmed
            }
            // Not before the database has done it. No other write comes in between.
            if (isGone) {
                writes.updateUnsaved(log) { it.copy(deletedExercises = it.deletedExercises + id) }
            }
            isGone
        }

    /**
     * Merges the Exercise [from] into the one with the ID [into], and deletes it. All its entries, in Workouts and in
     * Routines, then belong to that one, and nothing else about them changes. It does all of this or nothing.
     *
     * [change] is a last change to [from] that may not be saved yet. So it cannot get lost while the merge succeeds.
     */
    suspend fun merge(
        from: String,
        into: String,
        change: (Exercise) -> Exercise = { it }
    ): Result<MergeResult> = writes.run(log) {
        require(from != into) { "It cannot be merged into itself" }
        val result = database.withWriteTransaction {
            val removed = change(get(from))
            val remaining = get(into)
            val problem = removed.mergeProblem(remaining)
            if (problem != null) return@withWriteTransaction MergeResult.DoesNotFit(problem)
            // A screen with a change that is not saved yet does not read what the merge has saved. So it would not show the
            // entries of the removed Exercise any more. What Undo would bring back counts, too.
            if (writes.unsaved.value.isInWorkout(from)) {
                return@withWriteTransaction MergeResult.WorkoutNotSaved
            }
            if (writes.unsaved.value.isInRoutine(from)) {
                return@withWriteTransaction MergeResult.RoutineNotSaved
            }
            database.workouts().moveEntries(from, into)
            database.routines().moveEntries(from, into)
            // Before the other one gets its names. The database refuses it if anything still uses the Exercise.
            dao.delete(from)
            update(remaining.mergeWith(removed))
            MergeResult.Merged
        }
        // Not before the database has done it. No other write comes in between.
        if (result == MergeResult.Merged) {
            writes.updateUnsaved(log) { it.withMerged(from, into) }
        }
        result
    }

    private fun Exercise.canBecomeWhileUsed(after: Exercise): Boolean {
        fun Exercise.fixed() = parts.map { it.name to it.type } to sharedWeight
        if (isSuperset || after.isSuperset) return fixed() == after.fixed()
        return parts.single().type.canBecome(after.parts.single().type)
    }

    private suspend fun unlessNameTaken(exercise: Exercise, write: suspend () -> Unit): SaveResult {
        val keys = exercise.names.map(::nameKey)
        val owner = dao.findOther(exercise.id, keys)?.toExercise()
            // It can also have the same name twice
            ?: exercise.takeIf { keys.distinct() != keys }
        if (owner != null) return SaveResult.NameTaken(owner)
        write()
        return SaveResult.Saved
    }

    private suspend fun get(id: String) =
        checkNotNull(dao.find(id)) { "There is no such Exercise" }.toExercise()

    /** Not deleted and inserted again, because the Workouts refer to it. */
    private suspend fun update(exercise: Exercise) {
        dao.update(exercise.toRow())
        dao.deleteNames(exercise.id)
        dao.deleteParts(exercise.id)
        dao.deleteTags(exercise.id)
        dao.insertDetails(exercise)
    }
}

/** Adds the [exercise] with everything that belongs to it. */
internal suspend fun ExerciseDao.insert(exercise: Exercise) {
    insert(exercise.toRow())
    insertDetails(exercise)
}

private suspend fun ExerciseDao.insertDetails(exercise: Exercise) =
    insertDetails(exercise.toNameRows(), exercise.toPartRows(), exercise.toTagRows())

sealed interface SaveResult {
    data object Saved : SaveResult

    /** Nothing was saved, because [by] already has one of the names, as its own name or as an Alias. */
    data class NameTaken(val by: Exercise) : SaveResult
}

sealed interface MergeResult {
    data object Merged : MergeResult

    /** Nothing has changed. */
    sealed interface Refused : MergeResult

    /** The Sets of the one do not fit to the other. */
    data class DoesNotFit(val problem: MergeProblem) : Refused

    /** A Workout with the Exercise may still be saved. */
    data object WorkoutNotSaved : Refused

    /** The same for a Routine. */
    data object RoutineNotSaved : Refused
}

internal fun ExerciseRows.toExercise() = Exercise(
    id = exercise.id,
    name = names.single { it.isMain }.name,
    parts = parts.sortedBy { it.position }.map { it.toPart() },
    sharedWeight = exercise.sharedWeight,
    aliases = names.filterNot { it.isMain }.sortedBy { it.position }.map { it.name },
    tags = tags.map { it.tag }.toSet(),
    fixedNote = exercise.fixedNote,
    hidden = exercise.hidden
)

internal fun ExercisePartRow.toPart() = Part(type, defaultUnit, name)

private fun Exercise.toRow() = ExerciseRow(id, sharedWeight, fixedNote, hidden)

private fun Exercise.toNameRows() = names.mapIndexed { position, name ->
    ExerciseNameRow(nameKey(name), id, name, isMain = position == 0, position)
}

private fun Exercise.toPartRows() = parts.mapIndexed { position, part ->
    ExercisePartRow(id, position, part.name, part.type, part.defaultUnit)
}

private fun Exercise.toTagRows() = tags.map { ExerciseTagRow(id, it) }
