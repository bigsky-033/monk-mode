package com.bigsky033.monkmode.gymlog.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

internal const val BACKUP_FORMAT = "monk-mode/gym-log"
internal const val BACKUP_VERSION = 1

/**
 * What is in the file of a [Backup]. The names here are the ones in the file. Only what can be null is left out when there
 * is none. Everything else is always there, also an empty text or list.
 *
 * Every file has to stay readable forever. So a change to the model must not change anything here, and a change here
 * needs a new [BACKUP_VERSION]. The tests keep sample files of every version.
 *
 * Only one more name for an [ExerciseType] needs none. An app that does not know it refuses the file, and loses nothing.
 */
@Serializable
internal class BackupFile(
    val format: String,
    val version: Int,
    val exportedAt: String,
    val exercises: List<ExerciseInFile>,
    val routines: List<RoutineInFile>,
    val workouts: List<WorkoutInFile>
)

@Serializable
internal class ExerciseInFile(
    val id: String,
    val name: String,
    val aliases: List<String>,
    val tags: List<String>,
    val parts: List<PartInFile>,
    val sharedWeight: Boolean,
    val fixedNote: String,
    val hidden: Boolean
)

@Serializable
internal class PartInFile(val name: String, val type: String, val defaultUnit: String?)

@Serializable
internal class RoutineInFile(
    val id: String,
    val name: String,
    val entries: List<RoutineEntryInFile>
)

@Serializable
internal class RoutineEntryInFile(
    val exerciseId: String,
    val targetSets: Int?,
    val targetReps: String,
    val note: String
)

@Serializable
internal class WorkoutInFile(
    val date: String,
    val changedAt: String,
    val finished: Boolean,
    val note: String,
    val entries: List<EntryInFile>
)

@Serializable
internal class EntryInFile(
    val exerciseId: String,
    val routineId: String?,
    val targetSets: Int?,
    val targetReps: String,
    val routineNote: String,
    val note: String,
    val sets: List<SetInFile>
)

@Serializable
internal class SetInFile(
    val performed: Boolean,
    val warmUp: Boolean,
    val label: String,
    val note: String,
    val values: List<ValuesInFile>
)

/** The decimal numbers are here as their text. So no calculation can turn 62.5 into 62.50000001. */
@Serializable
internal class ValuesInFile(
    val weight: JsonPrimitive?,
    val unit: String?,
    val reps: Int?,
    val seconds: Int?,
    val speed: JsonPrimitive?,
    val incline: JsonPrimitive?
)

/** Not the name in the code, because that one can change. */
internal val ExerciseType.nameInFile: String
    get() = when (this) {
        ExerciseType.WeightAndReps -> "weight_reps"
        ExerciseType.Reps -> "reps"
        ExerciseType.WeightAndTime -> "weight_time"
        ExerciseType.Time -> "time"
        ExerciseType.Cardio -> "cardio"
        ExerciseType.Done -> "done"
    }

internal val WeightUnit.nameInFile: String
    get() = when (this) {
        WeightUnit.Kg -> "kg"
        WeightUnit.Lb -> "lb"
    }
