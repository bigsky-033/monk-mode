package com.bigsky033.monkmode.gymlog.data

import androidx.room3.withReadTransaction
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

/** The whole gym log at once, for a Backup. */
class GymLogData @Inject constructor(
    private val database: GymLogDatabase,
    private val writes: WriteQueue,
    private val clock: Clock
) {
    /**
     * Reads everything as it is at one moment, together with every change that the user has made before. A Workout that
     * could not be saved is there as it is on screen, because the Backup may be the only place that can still have it.
     */
    suspend fun readAll(): Backup = writes.read {
        database.withReadTransaction {
            val exercises = database.exercises().findAll().map { it.toExercise() }
                .sortedBy { nameKey(it.name) }
            val saved = database.workouts().findAll().map {
                SavedWorkout(it.toWorkout(), Instant.ofEpochMilli(it.workout.changedAt))
            }
            val unsaved = writes.unsavedWorkouts.value.onScreen
            Backup(exercises, if (unsaved == null) saved else saved.with(unsaved, exercises))
        }
    }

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
     * The same as [WorkoutStore] would make of it: an entry has the Exercise that a merge has given it meanwhile, and a
     * weight that the Exercise has got only meanwhile has a unit.
     */
    private suspend fun Workout.asSaved(saved: Workout?, exercises: List<Exercise>): Workout {
        val parts = exercises.associate { it.id to it.parts }
        val merged = withExercisesOf(saved, database.exercises())
        return merged.copy(
            entries = merged.entries.map {
                it.withUnits(parts.getValue(it.exerciseId))
            }
        )
    }
}

private fun WorkoutEntry.withUnits(parts: List<Part>) = copy(
    sets = sets.map { set ->
        set.copy(
            values = set.values.zip(parts) { values, part ->
                values.copy(unit = values.unit ?: part.defaultUnit)
            }
        )
    }
)
