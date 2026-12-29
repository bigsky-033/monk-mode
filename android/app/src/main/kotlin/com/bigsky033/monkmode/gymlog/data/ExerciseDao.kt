package com.bigsky033.monkmode.gymlog.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Transaction
    @Query("SELECT * FROM exercise")
    fun observeAll(): Flow<List<ExerciseRows>>

    @Transaction
    @Query(
        "SELECT exercise.* FROM exercise JOIN exercise_name ON exercise_id = id WHERE name_key = :nameKey"
    )
    suspend fun findByName(nameKey: String): ExerciseRows?

    @Insert
    suspend fun insert(
        exercise: ExerciseRow,
        names: List<ExerciseNameRow>,
        parts: List<ExercisePartRow>
    )
}
