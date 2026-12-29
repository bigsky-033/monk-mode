package com.bigsky033.monkmode.gymlog.data

import androidx.room3.withWriteTransaction
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.nameKey
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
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

    /** Adds a new [exercise], unless one of its names is taken. */
    suspend fun save(exercise: Exercise): Result<SaveResult> = writes.run {
        database.withWriteTransaction {
            val owner = dao.findByNames(exercise.names.map(::nameKey))
            if (owner == null) {
                dao.insert(
                    exercise.toRow(),
                    exercise.toNameRows(),
                    exercise.toPartRows(),
                    exercise.toTagRows()
                )
                SaveResult.Saved
            } else {
                SaveResult.NameTaken(owner.toExercise())
            }
        }
    }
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
