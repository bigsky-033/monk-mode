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

    /** In no particular order. */
    fun observeAll(): Flow<List<Exercise>> = dao.observeAll().map { all ->
        all.map { it.toExercise() }
    }

    /** Adds a new [exercise], unless its name is taken. */
    suspend fun save(exercise: Exercise): Result<SaveResult> = writes.run {
        database.withWriteTransaction {
            val owner = dao.findByName(nameKey(exercise.name))
            if (owner == null) {
                dao.insert(exercise.toRow(), exercise.toNameRows(), exercise.toPartRows())
                SaveResult.Saved
            } else {
                SaveResult.NameTaken(owner.toExercise())
            }
        }
    }
}

sealed interface SaveResult {
    data object Saved : SaveResult

    /** Nothing was saved, because [by] already has the name. */
    data class NameTaken(val by: Exercise) : SaveResult
}

private fun ExerciseRows.toExercise() = Exercise(
    id = exercise.id,
    name = names.single { it.isMain }.name,
    parts = parts.sortedBy { it.position }.map { Part(it.type, it.defaultUnit) }
)

private fun Exercise.toRow() = ExerciseRow(id)

private fun Exercise.toNameRows() =
    listOf(ExerciseNameRow(nameKey(name), id, name, isMain = true, position = 0))

private fun Exercise.toPartRows() = parts.mapIndexed { position, part ->
    ExercisePartRow(id, position, type = part.type, defaultUnit = part.defaultUnit)
}
