package com.bigsky033.monkmode.gymlog.data

import androidx.room3.PooledConnection
import androidx.room3.executeSQL
import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.SavedWorkout
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.nameKey
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

/** The whole gym log at once, for a Backup and for an import. */
class GymLogData @Inject constructor(
    private val database: GymLogDatabase,
    private val writes: WriteQueue,
    private val clock: Clock
) {
    /**
     * Reads everything as it is at one moment, together with every change that the user has made before. A Workout or a
     * Routine that could not be saved is there as the user has left it, because the Backup may be the only place that can
     * still have it.
     */
    suspend fun readAll(): Backup = writes.read { readNow() }

    /** How often [replaceAll] has worked. Android keeps the number together with the database. */
    suspend fun replacements(): Int = writes.read {
        database.useReaderConnection { it.readNumber(REPLACEMENTS) }
    }

    /**
     * Counts on from [number], for a database that was lost and starts from scratch. Its Previous Data still has the number
     * from before.
     */
    suspend fun countOnFrom(number: Int) = writes.read {
        database.useWriterConnection { it.executeSQL("$REPLACEMENTS = $number") }
    }

    /** Whether the database has nothing. Much faster than [readAll]. */
    suspend fun isEmpty(): Boolean = writes.read {
        database.useReaderConnection { it.readNumber(COUNT_FIRST_ONES) == 0 }
    }

    /**
     * Whether a Workout was finished after this [time]. One from the future does not count, because the clock was wrong. It
     * would be new again each time.
     */
    suspend fun isAnyFinishedSince(time: Instant): Boolean = writes.read {
        database.workouts().isAnyFinished(time.toEpochMilli(), until = clock.millis())
    }

    /**
     * Puts [new] in the place of everything that is there. [keep] first gets all of that, as from [readAll], and nothing
     * can change in between. It also gets the number that [replacements] will be, and that becomes true in the same moment
     * as the new data is there, also when the phone goes off meanwhile.
     *
     * When it throws, also because [keep] has, everything is as it was. When it returns, the phone has stored the new data,
     * if it could do so at once.
     */
    suspend fun replaceAll(new: Backup, keep: suspend (now: Backup, number: Int) -> Unit) =
        writes.replaceLog {
            val number = database.useReaderConnection { it.readNumber(REPLACEMENTS) } + 1
            keep(readNow(), number)
            database.withWriteTransaction {
                database.workouts().deleteAll()
                database.routines().deleteAll()
                database.exercises().deleteAll()
                new.exercises.forEach { database.exercises().insert(it) }
                new.routines.forEachIndexed { position, it ->
                    database.routines().insert(it, position)
                }
                new.workouts.forEach {
                    database.workouts().insert(it.workout, it.changedAt.toEpochMilli())
                }
                executeSQL("$REPLACEMENTS = $number")
                // Whatever the reason would be, nothing may be missing. The message does not say what is.
                check(readSaved() == new.inOrder()) { "The database has something else" }
            }
            runCatching { storeNow() }
            Unit
        }

    /**
     * Waits until the phone has really stored everything that was saved so far, and returns whether it has. Android does
     * this by itself, but only some time later.
     */
    suspend fun waitUntilStored(): Boolean = writes.read { storeNow() }

    /** SQLite answers whether something was in the way. */
    private suspend fun storeNow() =
        database.useWriterConnection { it.readNumber("PRAGMA wal_checkpoint(TRUNCATE)") == 0 }

    private suspend fun PooledConnection.readNumber(sql: String) = usePrepared(sql) {
        it.step()
        it.getInt(0)
    }

    private suspend fun readNow(): Backup = database.withReadTransaction {
        val saved = readSaved()
        val unsaved = writes.unsaved.value
        val withRoutines = saved.copy(routines = saved.routines.with(unsaved))
        unsaved.onScreen?.let { withRoutines.with(it.workout) } ?: withRoutines
    }

    private suspend fun readSaved() = Backup(
        exercises = database.exercises().findAll().map { it.toExercise() },
        routines = database.routines().findAll().map { it.toRoutine() },
        workouts = readWorkouts()
    ).inOrder()

    /**
     * In parts, and only within a transaction. Room keeps the 25 queries that it has used last, and closes every other one,
     * even while it still runs. Reading 5,000 Workouts at once needs more queries than that for their entries and Sets. So
     * it would fail.
     */
    private suspend fun readWorkouts(): List<SavedWorkout> = buildList {
        var last = ""
        do {
            val part = database.workouts().findNext(after = last, count = 100)
            part.mapTo(this) {
                SavedWorkout(it.toWorkout(), Instant.ofEpochMilli(it.workout.changedAt))
            }
            last = part.lastOrNull()?.workout?.date ?: last
        } while (part.isNotEmpty())
    }

    private suspend fun Backup.with(unsaved: Workout) =
        copy(workouts = workouts.with(unsaved, exercises))

    private suspend fun List<SavedWorkout>.with(
        unsaved: Workout,
        exercises: List<Exercise>
    ): List<SavedWorkout> {
        val saved = find { it.workout.date == unsaved.date }
        val newer = unsaved.asSaved(saved?.workout, exercises)
        // The screen learns a moment later that it is saved
        if (newer == saved?.workout) return this
        // As exact as if it were saved
        val changedAt = Instant.ofEpochMilli(clock.millis())
        return (this - listOfNotNull(saved) + SavedWorkout(newer, changedAt))
            .sortedBy { it.workout.date }
    }

    /**
     * The same as [WorkoutStore] would make of it: an entry has the Exercise that a merge has given it meanwhile, but no
     * link to a Routine that was deleted, and a weight that the Exercise has got only meanwhile has a unit.
     */
    private suspend fun Workout.asSaved(saved: Workout?, exercises: List<Exercise>): Workout {
        val parts = exercises.associate { it.id to it.parts }
        val merged = withExercisesOf(saved, database.exercises())
            .withoutDeletedRoutines(database.routines())
        return merged.copy(
            entries = merged.entries.map {
                it.withUnits(parts.getValue(it.exerciseId))
            }
        )
    }
}

/** The Exercises by name, and the oldest Workout first. The Routines are in the order of the user. */
internal fun Backup.inOrder() = copy(
    exercises = exercises.sortedBy { nameKey(it.name) },
    workouts = workouts.sortedBy { it.workout.date }
)

/**
 * SQLite reserves this number in the first bytes of a database for the app, and never looks at it itself. A change to it
 * belongs to its transaction, as a change to a table does.
 */
private const val REPLACEMENTS = "PRAGMA application_id"

private const val COUNT_FIRST_ONES =
    "SELECT EXISTS (SELECT 1 FROM exercise) + EXISTS (SELECT 1 FROM routine) + " +
        "EXISTS (SELECT 1 FROM workout)"

private fun WorkoutEntry.withUnits(parts: List<Part>) = copy(
    sets = sets.map { set ->
        set.copy(
            values = set.values.zip(parts) { values, part ->
                values.copy(unit = values.unit ?: part.defaultUnit)
            }
        )
    }
)
