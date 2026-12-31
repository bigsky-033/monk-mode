package com.bigsky033.monkmode.gymlog.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface RoutineDao {
    /** In the order of the user, as everywhere here. */
    @Transaction
    @Query("SELECT * FROM routine ORDER BY position")
    fun observeAll(): Flow<List<RoutineRows>>

    @Transaction
    @Query("SELECT * FROM routine ORDER BY position")
    suspend fun findAll(): List<RoutineRows>

    @Query("SELECT id FROM routine ORDER BY position")
    suspend fun findIds(): List<String>

    @Transaction
    @Query("SELECT * FROM routine WHERE id = :id")
    fun observe(id: String): Flow<RoutineRows?>

    @Transaction
    @Query("SELECT * FROM routine WHERE id = :id")
    suspend fun find(id: String): RoutineRows?

    /** Every Routine with the Exercise, with everything that it has. */
    @Transaction
    @Query(ROUTINES_WITH_EXERCISE)
    suspend fun findWith(exerciseId: String): List<RoutineRows>

    @Transaction
    @Query(ROUTINES_WITH_EXERCISE)
    fun observeWith(exerciseId: String): Flow<List<RoutineRows>>

    @Insert
    suspend fun insert(routine: RoutineRow, entries: List<RoutineEntryRow>)

    @Insert
    suspend fun insertEntries(entries: List<RoutineEntryRow>)

    @Query("UPDATE routine SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("UPDATE routine SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    @Query("DELETE FROM routine_entry WHERE routine_id = :routineId")
    suspend fun deleteEntries(routineId: String)

    @Query("DELETE FROM routine WHERE id = :id")
    suspend fun delete(id: String)

    /** Deletes every Routine, with all its entries. */
    @Query("DELETE FROM routine")
    suspend fun deleteAll()

    /** Deletes all entries of the Exercise, in every Routine. */
    @Query("DELETE FROM routine_entry WHERE exercise_id = :exerciseId")
    suspend fun deleteEntriesOf(exerciseId: String)

    /** Gives all entries of the Exercise [from] to the Exercise [into], in every Routine. */
    @Query("UPDATE routine_entry SET exercise_id = :into WHERE exercise_id = :from")
    suspend fun moveEntries(from: String, into: String)
}

private const val ROUTINES_WITH_EXERCISE = "SELECT * FROM routine " +
    "WHERE id IN (SELECT routine_id FROM routine_entry WHERE exercise_id = :exerciseId)"
