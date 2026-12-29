package com.bigsky033.monkmode.gymlog.data

import androidx.room3.ColumnInfo
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Relation
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit

@Entity(tableName = "exercise")
data class ExerciseRow(
    @PrimaryKey val id: String,
    @ColumnInfo("shared_weight") val sharedWeight: Boolean = false,
    @ColumnInfo("fixed_note") val fixedNote: String = "",
    val hidden: Boolean = false
)

/** Main names and Aliases are together in one table, so that the database lets no two Exercises share one. */
@Entity(
    tableName = "exercise_name",
    foreignKeys = [
        ForeignKey(ExerciseRow::class, ["id"], ["exercise_id"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("exercise_id")]
)
data class ExerciseNameRow(
    @PrimaryKey @ColumnInfo("name_key") val nameKey: String,
    @ColumnInfo("exercise_id") val exerciseId: String,
    val name: String,
    @ColumnInfo("is_main") val isMain: Boolean,
    val position: Int
)

/** The names of [type] and [defaultUnit] are stored as text, so renaming one in the code needs a migration. */
@Entity(
    tableName = "exercise_part",
    primaryKeys = ["exercise_id", "position"],
    foreignKeys = [
        ForeignKey(ExerciseRow::class, ["id"], ["exercise_id"], onDelete = ForeignKey.CASCADE)
    ]
)
data class ExercisePartRow(
    @ColumnInfo("exercise_id") val exerciseId: String,
    val position: Int,
    val name: String = "",
    val type: ExerciseType,
    @ColumnInfo("default_unit") val defaultUnit: WeightUnit?
)

@Entity(
    tableName = "exercise_tag",
    primaryKeys = ["exercise_id", "tag"],
    foreignKeys = [
        ForeignKey(ExerciseRow::class, ["id"], ["exercise_id"], onDelete = ForeignKey.CASCADE)
    ]
)
data class ExerciseTagRow(@ColumnInfo("exercise_id") val exerciseId: String, val tag: String)

/** An Exercise with everything that belongs to it. */
data class ExerciseRows(
    @Embedded val exercise: ExerciseRow,
    @Relation(parentColumns = ["id"], entityColumns = ["exercise_id"])
    val names: List<ExerciseNameRow>,
    @Relation(parentColumns = ["id"], entityColumns = ["exercise_id"])
    val parts: List<ExercisePartRow>,
    @Relation(parentColumns = ["id"], entityColumns = ["exercise_id"])
    val tags: List<ExerciseTagRow>
)
