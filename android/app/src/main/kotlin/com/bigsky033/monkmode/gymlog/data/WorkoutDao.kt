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

    /**
     * The date of the Workout in progress that was changed last, if that was between [from] and [to]. Several can have
     * been changed at once.
     */
    @Query(
        "SELECT date FROM workout WHERE finished = 0 AND changed_at BETWEEN :from AND :to " +
            "ORDER BY changed_at DESC, date DESC LIMIT 1"
    )
    suspend fun findInProgress(from: Long, to: Long): String?

    /** All Workouts in progress from before [today] that were changed last before [lastChange]. */
    @Transaction
    @Query(
        "SELECT * FROM workout WHERE finished = 0 AND date < :today AND changed_at < :lastChange " +
            "ORDER BY date"
    )
    suspend fun findForgotten(today: String, lastChange: Long): List<WorkoutRows>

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

    /**
     * Gives the Default Unit to all values without a unit, if their Part has one, in the Workout of [date] or in every
     * entry of [exerciseId]. They are from before the Part had a weight. So a weight that is entered there later has a
     * unit, as everywhere else.
     */
    @Query(
        "UPDATE set_value SET unit = (" +
            "SELECT default_unit FROM exercise_part " +
            "JOIN workout_entry ON workout_entry.exercise_id = exercise_part.exercise_id " +
            "JOIN workout_set ON workout_set.entry_id = workout_entry.id " +
            "WHERE workout_set.id = set_id AND exercise_part.position = part_position" +
            ") WHERE unit IS NULL AND set_id IN (" +
            "SELECT workout_set.id FROM workout_set " +
            "JOIN workout_entry ON workout_entry.id = workout_set.entry_id " +
            "WHERE workout_date = :date OR exercise_id = :exerciseId" +
            ")"
    )
    suspend fun addMissingUnits(date: String? = null, exerciseId: String? = null)
}
