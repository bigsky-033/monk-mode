package com.bigsky033.monkmode.gymlog.data

import androidx.room3.withWriteTransaction
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.move
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The Routines of the user. As with a [WorkoutStore], a screen needs a new one after an import. */
class RoutineStore @Inject constructor(
    private val database: GymLogDatabase,
    private val writes: WriteQueue
) {
    private val dao = database.routines()
    private val log = writes.currentLog

    /** In the order of the user. */
    fun observeAll(): Flow<List<Routine>> =
        dao.observeAll().map { all -> all.map { it.toRoutine() } }

    /** The Routine with this [id] as it is saved, and again after each change. Null when there is none. */
    fun observe(id: String): Flow<Routine?> = dao.observe(id).map { it?.toRoutine() }

    /** Adds a new [routine] right below the one with the ID [below], or else at the end. */
    suspend fun add(routine: Routine, below: String? = null): Result<Unit> = writes.run(log) {
        database.withWriteTransaction {
            val ids = dao.findIds()
            val place = ids.indexOf(below).takeIf { it >= 0 }?.plus(1) ?: ids.size
            dao.insert(routine, place)
            // All of them, because a deleted Routine leaves a gap
            dao.setOrder(ids.take(place) + routine.id + ids.drop(place))
        }
    }

    /**
     * Saves what [change] makes of the Routine with this [id], and returns the Routine as it was before. When there is
     * none any more, it changes nothing and returns null.
     *
     * An entry that is saved keeps the Exercise it has there, because only a merge can give it another one.
     */
    suspend fun edit(id: String, change: (Routine) -> Routine): Result<Routine?> = writes.run(log) {
        val before = dao.find(id)?.toRoutine()
        val after = before?.let(change)?.withExercisesOf(before)
        if (after != null && after != before) database.withWriteTransaction { update(after) }
        before
    }

    /** Deletes the Routine with this [id], and nothing else. */
    suspend fun delete(id: String): Result<Unit> = writes.run(log) {
        dao.delete(id)
    }

    /** Moves the Routine with this [id] by this many [places] down, or up when they are negative. */
    suspend fun move(id: String, places: Int): Result<Unit> = writes.run(log) {
        database.withWriteTransaction {
            dao.setOrder(dao.findIds().move(places) { it == id })
        }
    }

    /** The row of the Routine stays, because something else may refer to it. */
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
