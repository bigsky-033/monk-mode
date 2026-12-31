package com.bigsky033.monkmode.gymlog.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A complete copy of the gym log. */
data class Backup(
    /** Also the hidden ones. */
    val exercises: List<Exercise>,
    /** In the order of the user. */
    val routines: List<Routine>,
    /** Also those in progress. */
    val workouts: List<SavedWorkout>
)

data class SavedWorkout(
    val workout: Workout,
    /** The time of the last change. It decides when a Workout in progress is a Forgotten Workout. */
    val changedAt: Instant
)

/**
 * What of it a file has. The IDs of all entries and Sets are empty, also those of Routine Entries, and there is no
 * Original Weight. So this is equal for two Backups when they lead to the same file.
 */
fun Backup.asInFile(): Backup = copy(
    routines = routines.map { routine ->
        routine.copy(entries = routine.entries.map { it.copy(id = "") })
    },
    workouts = workouts.map { saved ->
        val entries = saved.workout.entries.map { entry ->
            entry.copy(id = "", sets = entry.sets.map { it.asInFile() })
        }
        saved.copy(workout = saved.workout.copy(entries = entries))
    }
)

private fun WorkoutSet.asInFile() =
    copy(id = "", values = values.map { it.copy(originalWeight = null) })

internal val FileTime = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)

/** The name for the file of a Backup from this [time], such as `gym-log-20300514-193200.json`. */
fun backupFileName(time: LocalDateTime): String = "gym-log-${FileTime.format(time)}.json"
