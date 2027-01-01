package com.bigsky033.monkmode.gymlog.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Transaction
    @Query("SELECT * FROM exercise")
    fun observeAll(): Flow<List<ExerciseRows>>

    @Transaction
    @Query("SELECT * FROM exercise")
    suspend fun findAll(): List<ExerciseRows>

    @Transaction
    @Query("SELECT * FROM exercise WHERE id = :id")
    suspend fun find(id: String): ExerciseRows?

    /** The Parts of these Exercises, each in its order. */
    @Query("SELECT * FROM exercise_part WHERE exercise_id IN (:ids) ORDER BY exercise_id, position")
    suspend fun findParts(ids: Set<String>): List<ExercisePartRow>

    /** An Exercise that has one of the names, but not the one with this [id]. */
    @Transaction
    @Query(
        "SELECT * FROM exercise WHERE id != :id AND " +
            "id IN (SELECT exercise_id FROM exercise_name WHERE name_key IN (:nameKeys)) LIMIT 1"
    )
    suspend fun findOther(id: String, nameKeys: List<String>): ExerciseRows?

    @Query("SELECT EXISTS (SELECT 1 FROM workout_entry WHERE exercise_id = :id)")
    suspend fun isInWorkout(id: String): Boolean

    @Query("SELECT EXISTS (SELECT 1 FROM workout_entry WHERE exercise_id = :id)")
    fun observeIsInWorkout(id: String): Flow<Boolean>

    @Query("SELECT EXISTS (SELECT 1 FROM routine_entry WHERE exercise_id = :id)")
    fun observeIsInRoutine(id: String): Flow<Boolean>

    @Insert
    suspend fun insert(exercise: ExerciseRow)

    @Update
    suspend fun update(exercise: ExerciseRow)

    /** What belongs to an Exercise. */
    @Insert
    suspend fun insertDetails(
        names: List<ExerciseNameRow>,
        parts: List<ExercisePartRow>,
        tags: List<ExerciseTagRow>
    )

    /** Fails when a Workout or a Routine still has it. */
    @Query("DELETE FROM exercise WHERE id = :id")
    suspend fun delete(id: String)

    /** Fails when there is a Workout or a Routine with one of them. */
    @Query("DELETE FROM exercise")
    suspend fun deleteAll()

    @Query("DELETE FROM exercise_name WHERE exercise_id = :id")
    suspend fun deleteNames(id: String)

    @Query("DELETE FROM exercise_part WHERE exercise_id = :id")
    suspend fun deleteParts(id: String)

    @Query("DELETE FROM exercise_tag WHERE exercise_id = :id")
    suspend fun deleteTags(id: String)
}
