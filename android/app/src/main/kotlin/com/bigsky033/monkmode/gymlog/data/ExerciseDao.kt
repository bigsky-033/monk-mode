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
        "SELECT * FROM exercise " +
            "WHERE id IN (SELECT exercise_id FROM exercise_name WHERE name_key IN (:nameKeys)) LIMIT 1"
    )
    suspend fun findByNames(nameKeys: List<String>): ExerciseRows?

    @Insert
    suspend fun insert(
        exercise: ExerciseRow,
        names: List<ExerciseNameRow>,
        parts: List<ExercisePartRow>,
        tags: List<ExerciseTagRow>
    )
}
