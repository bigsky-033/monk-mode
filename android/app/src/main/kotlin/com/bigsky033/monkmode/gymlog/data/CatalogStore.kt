package com.bigsky033.monkmode.gymlog.data

import androidx.room3.withWriteTransaction
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.nameKey
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** The Exercises the user has created. */
class CatalogStore @Inject constructor(
    private val database: GymLogDatabase,
    private val writes: WriteQueue
) {
    private val dao = database.exercises()

    /** Also the hidden ones, in no particular order. */
    fun observeAll(): Flow<List<Exercise>> = dao.observeAll().map { all ->
        all.map { it.toExercise() }
    }

    /** Whether a Workout uses the Exercise with this [id]. One that is on screen counts, even if it is not saved. */
    fun observeIsUsed(id: String): Flow<Boolean> =
        combine(dao.observeIsUsed(id), writes.unsavedWorkout) { isSaved, unsaved ->
            isSaved || unsaved.uses(id)
        }

    private suspend fun isUsed(id: String) = dao.isUsed(id) || writes.unsavedWorkout.value.uses(id)

    private fun Workout?.uses(id: String) = this != null && entries.any { it.exerciseId == id }

    /** Adds a new [exercise], unless one of its names is taken. */
    suspend fun save(exercise: Exercise): Result<SaveResult> = writes.run {
        database.withWriteTransaction {
            unlessNameTaken(exercise) {
                dao.insert(exercise.toRow())
                insertDetails(exercise)
            }
        }
    }

    /**
     * Saves what [change] makes of the Exercise with this [id], unless one of its names is taken. [change] gets the
     * Exercise as it is saved. So of several quick edits, none takes back another.
     *
     * Once a Workout uses the Exercise, its Parts are fixed, except for what [ExerciseType.canBecome] allows.
     */
    suspend fun edit(id: String, change: (Exercise) -> Exercise): Result<SaveResult> = writes.run {
        database.withWriteTransaction {
            val before = checkNotNull(dao.find(id)) { "There is no such Exercise" }.toExercise()
            val after = change(before).also { require(it.id == id) }
            if (after == before) return@withWriteTransaction SaveResult.Saved
            if (isUsed(id)) require(before.canBecomeWhileUsed(after)) { "Its types are fixed" }
            unlessNameTaken(after) {
                // Not deleted and inserted again, because the Workouts refer to it
                dao.update(after.toRow())
                dao.deleteNames(id)
                dao.deleteParts(id)
                dao.deleteTags(id)
                insertDetails(after)
                database.workouts().addMissingUnits(exerciseId = id)
            }
        }
    }

    /** Deletes the Exercise with this [id], unless a Workout uses it. Returns whether it is gone. */
    suspend fun delete(id: String): Result<Boolean> = writes.run {
        database.withWriteTransaction {
            val isUsed = isUsed(id)
            if (!isUsed) dao.delete(id)
            !isUsed
        }
    }

    private fun Exercise.canBecomeWhileUsed(after: Exercise) = parts.size == after.parts.size &&
        parts.zip(after.parts).all { (old, new) -> old.type.canBecome(new.type) }

    private suspend fun unlessNameTaken(exercise: Exercise, write: suspend () -> Unit): SaveResult {
        val keys = exercise.names.map(::nameKey)
        val owner = dao.findOther(exercise.id, keys)?.toExercise()
            // It can also have the same name twice
            ?: exercise.takeIf { keys.distinct() != keys }
        if (owner != null) return SaveResult.NameTaken(owner)
        write()
        return SaveResult.Saved
    }

    private suspend fun insertDetails(exercise: Exercise) =
        dao.insertDetails(exercise.toNameRows(), exercise.toPartRows(), exercise.toTagRows())
}

sealed interface SaveResult {
    data object Saved : SaveResult

    /** Nothing was saved, because [by] already has one of the names, as its own name or as an Alias. */
    data class NameTaken(val by: Exercise) : SaveResult
}

private fun ExerciseRows.toExercise() = Exercise(
    id = exercise.id,
    name = names.single { it.isMain }.name,
    parts = parts.sortedBy { it.position }.map { Part(it.type, it.defaultUnit) },
    aliases = names.filterNot { it.isMain }.sortedBy { it.position }.map { it.name },
    tags = tags.map { it.tag }.toSet(),
    fixedNote = exercise.fixedNote,
    hidden = exercise.hidden
)

private fun Exercise.toRow() = ExerciseRow(id, fixedNote = fixedNote, hidden = hidden)

private fun Exercise.toNameRows() = names.mapIndexed { position, name ->
    ExerciseNameRow(nameKey(name), id, name, isMain = position == 0, position)
}

private fun Exercise.toPartRows() = parts.mapIndexed { position, part ->
    ExercisePartRow(id, position, type = part.type, defaultUnit = part.defaultUnit)
}

private fun Exercise.toTagRows() = tags.map { ExerciseTagRow(id, it) }
