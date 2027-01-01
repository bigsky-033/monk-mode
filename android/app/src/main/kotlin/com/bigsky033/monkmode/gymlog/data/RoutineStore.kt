package com.bigsky033.monkmode.gymlog.data

import androidx.room3.withWriteTransaction
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.move
import com.bigsky033.monkmode.gymlog.domain.withoutExercises
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The Routines of the user. As with a [WorkoutStore], a screen needs a new one after an import. */
class RoutineStore @Inject constructor(
    private val database: GymLogDatabase,
    private val writes: WriteQueue
) {
    private val dao = database.routines()
    private val log = writes.currentLog

    /** In the order of the user, and as they have left them, also when a change could not be saved. */
    fun observeAll(): Flow<List<Routine>> =
        combine(dao.observeAll().untilItCanBeRead(writes), writes.unsaved) { saved, unsaved ->
            saved.map { it.toRoutine() }.with(unsaved)
        }.distinctUntilChanged()

    /** The Routine with this [id] as it is saved, and again after each change. Null when there is none. */
    fun observe(id: String): Flow<Routine?> =
        dao.observe(id).untilItCanBeRead(writes).map { it?.toRoutine() }

    /** Adds a new [routine] right below the one with the ID [below], or else at the end. */
    suspend fun add(routine: Routine, below: String? = null): Result<Unit> = writes.run(log) {
        database.withWriteTransaction {
            val ids = dao.findIds()
            val place = ids.indexOf(below).takeIf { it >= 0 }?.plus(1) ?: ids.size
            dao.insert(writes.unsaved.value.withExistingExercises(routine), place)
            // All of them, because a deleted Routine leaves a gap
            dao.setOrder(ids.take(place) + routine.id + ids.drop(place))
        }
    }

    /**
     * Saves what [change] makes of the Routine with this [id], and returns the Routine as it was before. When there is
     * none any more, it changes nothing and returns null.
     *
     * An entry that is saved keeps the Exercise it has there, because only a merge can give it another one. An entry of an
     * Exercise that was merged meanwhile gets the one that is left, and the entries of one that was deleted are left out.
     */
    suspend fun edit(id: String, change: (Routine) -> Routine): Result<Routine?> {
        // As it is now, before this waits for its turn. A newer change is saved by an edit of its own.
        val unsaved = writes.unsaved.value.routines[id]
        return writes.run(log) {
            val before = dao.find(id)?.toRoutine()
            val changed = before?.let(change)?.let(writes.unsaved.value::withExistingExercises)
            val after = changed?.withExercisesOf(before)
            if (after != null && after != before) database.withWriteTransaction { update(after) }
            updateUnsaved {
                val isSaved = it[id]?.change === unsaved?.change && it[id]?.routine == changed
                // A Routine that is gone has nothing to save
                if (isSaved || before == null) it - id else it
            }
            before
        }
    }

    /** Tells each time when [withoutDeletedExercises] may leave out something more. */
    fun observeDeletedExercises(): Flow<Set<String>> = writes.observeDeletedExercises()

    /** What is left of a [routine] from before when an Exercise was deleted meanwhile. */
    fun withoutDeletedExercises(routine: Routine): Routine =
        routine.withoutExercises(writes.unsaved.value.deletedExercises)

    /** Deletes the Routine with this [id], and nothing else. */
    suspend fun delete(id: String): Result<Unit> = writes.run(log) {
        dao.delete(id)
        updateUnsaved { it - id }
    }

    /** Moves the Routine with this [id] by this many [places] down, or up when they are negative. */
    suspend fun move(id: String, places: Int): Result<Unit> = writes.run(log) {
        database.withWriteTransaction {
            dao.setOrder(dao.findIds().move(places) { it == id })
        }
    }

    /**
     * Tells of a [routine] that is on screen but not saved yet. It stays unsaved until [edit] has saved this very one, also
     * when the user leaves the screen meanwhile. Until then, nobody can merge an Exercise that it has into another one. When
     * one was merged a moment before, its entries count for the one that is left. When one is deleted, it is left out of the
     * [routine], and the user was told so.
     */
    fun setUnsaved(routine: Routine) =
        updateUnsaved { it + (routine.id to UnsavedRoutine(routine)) }

    /** What could not be saved so far of the Routine with this [id]. Null when everything is saved. */
    fun findUnsaved(id: String): Routine? = writes.unsaved.value.routines[id]?.routine

    /** Tries again to save every Routine with a change that could not be saved. */
    suspend fun saveUnsaved() = writes.unsaved.value.routines.keys.forEach { id ->
        // Looks again when it is its turn, because the user can have gone on meanwhile
        edit(id) { findUnsaved(id) ?: it }
    }

    private fun updateUnsaved(
        change: (Map<String, UnsavedRoutine>) -> Map<String, UnsavedRoutine>
    ) = writes.updateUnsaved(log) { it.copy(routines = change(it.routines)) }

    /** The row of the Routine stays. If it was deleted and added again, its Workouts would lose the link to it. */
    private suspend fun update(routine: Routine) {
        dao.rename(routine.id, routine.name)
        dao.deleteEntries(routine.id)
        dao.insertEntries(routine.toEntryRows())
    }
}

/** Adds the [routine] with its entries at this [position]. */
internal suspend fun RoutineDao.insert(routine: Routine, position: Int) =
    insert(RoutineRow(routine.id, routine.name, position), routine.toEntryRows())

/** Puts the Routines with these [ids] in this order. They have to be all there are. */
private suspend fun RoutineDao.setOrder(ids: List<String>) =
    ids.forEachIndexed { position, id -> setPosition(id, position) }

/** With the changes that could not be saved. */
internal fun List<Routine>.with(unsaved: UnsavedChanges): List<Routine> =
    map { unsaved.routines[it.id]?.routine?.withExercisesOf(it) ?: it }

/** An entry that is [saved] keeps the Exercise that it has there. */
internal fun Routine.withExercisesOf(saved: Routine?): Routine {
    val exerciseIds = saved?.entries.orEmpty().associate { it.id to it.exerciseId }
    return copy(
        entries = entries.map { it.copy(exerciseId = exerciseIds[it.id] ?: it.exerciseId) }
    )
}

internal fun RoutineRows.toRoutine() = Routine(
    id = routine.id,
    name = routine.name,
    entries = entries.sortedBy { it.position }.map {
        RoutineEntry(it.id, it.exerciseId, it.targetSets, it.targetReps, it.note)
    }
)

private fun Routine.toEntryRows() = entries.mapIndexed { position, it ->
    RoutineEntryRow(it.id, id, position, it.exerciseId, it.targetSets, it.targetReps, it.note)
}
