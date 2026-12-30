package com.bigsky033.monkmode.gymlog.data

import androidx.room3.withReadTransaction
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.SavedWorkout
import com.bigsky033.monkmode.gymlog.domain.nameKey
import java.time.Instant
import javax.inject.Inject

/** The whole gym log at once, for a Backup. */
class GymLogData @Inject constructor(
    private val database: GymLogDatabase,
    private val writes: WriteQueue
) {
    /** Reads everything as it is at one moment, together with every change that the user has made before. */
    suspend fun readAll(): Backup = writes.read {
        database.withReadTransaction {
            Backup(
                exercises = database.exercises().findAll().map { it.toExercise() }
                    .sortedBy { nameKey(it.name) },
                workouts = database.workouts().findAll().map {
                    SavedWorkout(it.toWorkout(), Instant.ofEpochMilli(it.workout.changedAt))
                }
            )
        }
    }
}
