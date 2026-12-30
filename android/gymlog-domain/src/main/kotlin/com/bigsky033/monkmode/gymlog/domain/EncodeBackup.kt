package com.bigsky033.monkmode.gymlog.domain

import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral

private val BackupJson = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
    // Leaves out what is null
    explicitNulls = false
}

/** The text for the file of a [backup]. The lists keep their order. */
fun encodeBackup(backup: Backup, exportedAt: OffsetDateTime): String = BackupJson.encodeToString(
    BackupFile(
        format = BACKUP_FORMAT,
        version = BACKUP_VERSION,
        exportedAt = DateTimeFormatter.ISO_OFFSET_DATE_TIME
            .format(exportedAt.truncatedTo(ChronoUnit.SECONDS)),
        exercises = backup.exercises.map { it.toFile() },
        routines = JsonArray(emptyList()),
        workouts = backup.workouts.map { it.toFile() }
    )
)

private fun Exercise.toFile() = ExerciseInFile(
    id = id,
    name = name,
    aliases = aliases,
    tags = tags.sortedWith(compareBy(::nameKey, { it })),
    parts = parts.map { PartInFile(it.name, it.type.nameInFile, it.defaultUnit?.nameInFile) },
    sharedWeight = sharedWeight,
    fixedNote = fixedNote,
    hidden = hidden
)

private fun SavedWorkout.toFile() = WorkoutInFile(
    date = workout.date.toString(),
    changedAt = changedAt.toString(),
    finished = workout.finished,
    note = workout.note,
    entries = workout.entries.map { it.toFile() }
)

private fun WorkoutEntry.toFile() = EntryInFile(
    exerciseId = exerciseId,
    // The next four are only for a Workout that starts from a Routine
    routineId = null,
    targetSets = null,
    targetReps = "",
    routineNote = "",
    note = note,
    sets = sets.map { it.toFile() }
)

private fun WorkoutSet.toFile() = SetInFile(
    performed = performed,
    warmUp = warmUp,
    label = label,
    note = note,
    values = values.map { it.toFile() }
)

/** Without the Original Weight, which is no record of what was done. */
private fun PartValues.toFile() = ValuesInFile(
    weight = weight?.let(::decimal),
    unit = unit?.nameInFile,
    reps = reps,
    seconds = seconds,
    speed = speed?.let(::decimal),
    incline = incline?.let(::decimal)
)

private fun decimal(hundredths: Int): JsonPrimitive =
    JsonUnquotedLiteral(hundredthsText(hundredths))
