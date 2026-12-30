package com.bigsky033.monkmode.gymlog.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A complete copy of the gym log. */
data class Backup(
    /** Also the hidden ones. */
    val exercises: List<Exercise>,
    /** Also those in progress. */
    val workouts: List<SavedWorkout>
)

data class SavedWorkout(
    val workout: Workout,
    /** The time of the last change. It decides when a Workout in progress is a Forgotten Workout. */
    val changedAt: Instant
)

private val FileTime = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)

/** The name for the file of a Backup from this [time], such as `gym-log-20300514-193200.json`. */
fun backupFileName(time: LocalDateTime): String = "gym-log-${FileTime.format(time)}.json"
