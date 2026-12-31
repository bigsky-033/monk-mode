package com.bigsky033.monkmode.gymlog.data

import androidx.room3.ColumnInfo
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Relation
import com.bigsky033.monkmode.gymlog.domain.WeightUnit

@Entity(tableName = "workout")
data class WorkoutRow(
    /** Such as `2027-01-04`, so that the order of the text is the order of the dates. */
    @PrimaryKey val date: String,
    val finished: Boolean,
    /** The time of the last edit, in milliseconds since 1970. */
    @ColumnInfo("changed_at") val changedAt: Long,
    val note: String
)

@Entity(
    tableName = "workout_entry",
    foreignKeys = [
        ForeignKey(WorkoutRow::class, ["date"], ["workout_date"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ExerciseRow::class, ["id"], ["exercise_id"], onDelete = ForeignKey.RESTRICT),
        // The Workout stays as it is when its Routine is deleted
        ForeignKey(RoutineRow::class, ["id"], ["routine_id"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("workout_date"), Index("exercise_id"), Index("routine_id")]
)
data class WorkoutEntryRow(
    @PrimaryKey val id: String,
    @ColumnInfo("workout_date") val workoutDate: String,
    val position: Int,
    @ColumnInfo("exercise_id") val exerciseId: String,
    val note: String,
    @ColumnInfo("routine_id") val routineId: String?,
    @ColumnInfo("target_sets") val targetSets: Int?,
    // The entries from before version 3 have the default ones
    @ColumnInfo("target_reps", defaultValue = "") val targetReps: String,
    @ColumnInfo("routine_note", defaultValue = "") val routineNote: String
)

@Entity(
    tableName = "workout_set",
    foreignKeys = [
        ForeignKey(WorkoutEntryRow::class, ["id"], ["entry_id"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("entry_id")]
)
data class WorkoutSetRow(
    @PrimaryKey val id: String,
    @ColumnInfo("entry_id") val entryId: String,
    val position: Int,
    val performed: Boolean,
    @ColumnInfo("warm_up") val warmUp: Boolean,
    val label: String,
    val note: String
)

/**
 * What was done of one Part in a Set. The [weight] is in hundredths of the [unit], and the [originalWeight] in those of
 * the other unit. The [speed] is in hundredths of a km/h, and the [incline] in hundredths of a percent.
 */
@Entity(
    tableName = "set_value",
    primaryKeys = ["set_id", "part_position"],
    foreignKeys = [
        ForeignKey(WorkoutSetRow::class, ["id"], ["set_id"], onDelete = ForeignKey.CASCADE)
    ]
)
data class SetValueRow(
    @ColumnInfo("set_id") val setId: String,
    @ColumnInfo("part_position") val partPosition: Int,
    val weight: Int?,
    val unit: WeightUnit?,
    val reps: Int?,
    val seconds: Int?,
    val speed: Int?,
    val incline: Int?,
    @ColumnInfo("original_weight") val originalWeight: Int?
)

/** A Workout with everything that belongs to it. */
data class WorkoutRows(
    @Embedded val workout: WorkoutRow,
    @Relation(
        entity = WorkoutEntryRow::class,
        parentColumns = ["date"],
        entityColumns = ["workout_date"]
    )
    val entries: List<WorkoutEntryRows>
)

data class WorkoutEntryRows(
    @Embedded val entry: WorkoutEntryRow,
    @Relation(entity = WorkoutSetRow::class, parentColumns = ["id"], entityColumns = ["entry_id"])
    val sets: List<WorkoutSetRows>
)

data class WorkoutSetRows(
    @Embedded val set: WorkoutSetRow,
    @Relation(parentColumns = ["id"], entityColumns = ["set_id"])
    val values: List<SetValueRow>
)

/** A Set together with what the history of its Exercise shows of the Workout around it. */
data class HistorySetRow(
    @ColumnInfo("workout_date") val workoutDate: String,
    @ColumnInfo("entry_note") val entryNote: String,
    @Embedded val set: WorkoutSetRow
)
