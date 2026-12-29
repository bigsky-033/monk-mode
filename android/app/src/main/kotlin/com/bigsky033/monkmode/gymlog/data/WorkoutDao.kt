package com.bigsky033.monkmode.gymlog.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {
    @Transaction
    @Query("SELECT * FROM workout WHERE date = :date")
    fun observe(date: String): Flow<WorkoutRows?>

    @Transaction
    @Query("SELECT * FROM workout WHERE date = :date")
    suspend fun find(date: String): WorkoutRows?

    /** The date of the Workout that was changed last, if that was between [from] and [to]. */
    @Query(
        "SELECT date FROM workout WHERE changed_at BETWEEN :from AND :to ORDER BY changed_at DESC LIMIT 1"
    )
    suspend fun findLastChanged(from: Long, to: Long): String?

    /** Once for each time an Exercise was used, the latest one first. */
    @Query("SELECT exercise_id FROM workout_entry ORDER BY workout_date DESC, position DESC")
    fun observeUsedExercises(): Flow<List<String>>

    @Query("DELETE FROM workout WHERE date = :date")
    suspend fun delete(date: String)

    @Insert
    suspend fun insert(
        workout: WorkoutRow,
        entries: List<WorkoutEntryRow>,
        sets: List<WorkoutSetRow>,
        values: List<SetValueRow>
    )
}
