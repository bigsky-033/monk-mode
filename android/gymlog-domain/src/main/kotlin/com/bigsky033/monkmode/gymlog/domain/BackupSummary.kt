package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate

/** How much is in a [Backup]. So the user can tell one from another. */
data class BackupSummary(
    /** Also the hidden ones. */
    val exercises: Int,
    val routines: Int,
    val workouts: Int,
    /** The date of the first Workout, and of the last one. Null without any. */
    val dates: ClosedRange<LocalDate>?
) {
    val isEmpty get() = exercises == 0 && routines == 0 && workouts == 0
}

fun Backup.summary(): BackupSummary {
    val dates = workouts.map { it.workout.date }
    val first = dates.minOrNull()
    val last = dates.maxOrNull()
    return BackupSummary(
        exercises = exercises.size,
        routines = routines.size,
        workouts = workouts.size,
        dates = if (first != null && last != null) first..last else null
    )
}
