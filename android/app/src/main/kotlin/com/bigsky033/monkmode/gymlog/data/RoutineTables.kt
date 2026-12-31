package com.bigsky033.monkmode.gymlog.data

import androidx.room3.ColumnInfo
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Relation

@Entity(tableName = "routine")
data class RoutineRow(
    @PrimaryKey val id: String,
    val name: String,
    /** The place in the list of all Routines. */
    val position: Int
)

@Entity(
    tableName = "routine_entry",
    foreignKeys = [
        ForeignKey(RoutineRow::class, ["id"], ["routine_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ExerciseRow::class, ["id"], ["exercise_id"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index("routine_id"), Index("exercise_id")]
)
data class RoutineEntryRow(
    @PrimaryKey val id: String,
    @ColumnInfo("routine_id") val routineId: String,
    val position: Int,
    @ColumnInfo("exercise_id") val exerciseId: String,
    @ColumnInfo("target_sets") val targetSets: Int?,
    @ColumnInfo("target_reps") val targetReps: String,
    val note: String
)

/** A Routine with everything that belongs to it. */
data class RoutineRows(
    @Embedded val routine: RoutineRow,
    @Relation(parentColumns = ["id"], entityColumns = ["routine_id"])
    val entries: List<RoutineEntryRow>
)
