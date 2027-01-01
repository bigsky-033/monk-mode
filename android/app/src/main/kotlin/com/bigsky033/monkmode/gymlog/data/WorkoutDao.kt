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

    /** The next Workouts after the date [after], up to [count] of them. The oldest one is the first. */
    @Transaction
    @Query("SELECT * FROM workout WHERE date > :after ORDER BY date LIMIT :count")
    suspend fun findNext(after: String, count: Int): List<WorkoutRows>

    /** Every Workout with the Exercise, with everything that it has. */
    @Transaction
    @Query(WORKOUTS_WITH_EXERCISE)
    suspend fun findWith(exerciseId: String): List<WorkoutRows>

    @Transaction
    @Query(WORKOUTS_WITH_EXERCISE)
    fun observeWith(exerciseId: String): Flow<List<WorkoutRows>>

    /**
     * The latest date from [first] to [last] with a Workout in progress that was changed between [from] and [to].
     */
    @Query(
        "SELECT MAX(date) FROM workout WHERE finished = 0 " +
            "AND date BETWEEN :first AND :last AND changed_at BETWEEN :from AND :to"
    )
    suspend fun findInProgress(first: String, last: String, from: Long, to: Long): String?

    @Query("SELECT EXISTS (SELECT 1 FROM workout WHERE finished = 0)")
    suspend fun isAnyInProgress(): Boolean

    /** Only by the time of the last change, whatever the date of the Workout is. */
    @Query(
        "SELECT EXISTS (SELECT 1 FROM workout WHERE finished = 1 " +
            "AND changed_at > :after AND changed_at <= :until)"
    )
    suspend fun isAnyFinished(after: Long, until: Long): Boolean

    /** All Workouts in progress from before [today] that were changed last before [lastChange]. */
    @Transaction
    @Query(
        "SELECT * FROM workout WHERE finished = 0 AND date < :today AND changed_at < :lastChange " +
            "ORDER BY date"
    )
    suspend fun findForgotten(today: String, lastChange: Long): List<WorkoutRows>

    /** The dates of all Workouts, the oldest one first. */
    @Query("SELECT date FROM workout ORDER BY date")
    fun observeDates(): Flow<List<String>>

    /** Once for each time an Exercise was used, the latest one first. */
    @Query("SELECT exercise_id FROM workout_entry ORDER BY workout_date DESC, position DESC")
    fun observeUsedExercises(): Flow<List<String>>

    /** Once for each Set of the Exercise that has a label, the latest one first. Without the Sets of [exceptDate]. */
    @Query(
        "SELECT label FROM workout_set JOIN workout_entry ON workout_entry.id = entry_id " +
            "WHERE exercise_id = :exerciseId AND workout_date != :exceptDate AND label != '' " +
            "ORDER BY workout_date DESC, workout_entry.position DESC, workout_set.position DESC"
    )
    fun observeLabels(exerciseId: String, exceptDate: String): Flow<List<String>>

    /**
     * All performed Sets of the Exercise with their values. The latest date is first, and each date is in the order
     * performed. One query, however many Sets there are.
     */
    @Query(
        "SELECT workout_date, workout_entry.note AS entry_note, workout_set.*, set_value.* " +
            "FROM workout_entry " +
            "JOIN workout_set ON workout_set.entry_id = workout_entry.id " +
            "JOIN set_value ON set_value.set_id = workout_set.id " +
            "WHERE exercise_id = :exerciseId AND performed = 1 " +
            "ORDER BY workout_date DESC, workout_entry.position, workout_set.position, part_position"
    )
    fun observeHistory(exerciseId: String): Flow<Map<HistorySetRow, List<SetValueRow>>>

    /**
     * Of all entries with these Exercises [before] a date, the latest one for each combination of Exercise, Routine and
     * units, the latest first. Only performed Sets count here, but the entries have all. The units are those of the weights
     * in each Part. So there are only a few entries, however many years the log has.
     */
    @Transaction
    @Query(
        "SELECT * FROM workout_entry WHERE id IN (" +
            "SELECT id FROM (" +
            "SELECT id, ROW_NUMBER() OVER (" +
            "PARTITION BY exercise_id, routine_id, units " +
            "ORDER BY workout_date DESC, position DESC" +
            ") AS place FROM (" +
            "SELECT workout_entry.id, exercise_id, routine_id, workout_date, " +
            "workout_entry.position, GROUP_CONCAT(" +
            "DISTINCT CASE WHEN weight IS NOT NULL THEN part_position || unit END" +
            ") AS units FROM workout_entry " +
            "JOIN workout_set ON workout_set.entry_id = workout_entry.id " +
            "JOIN set_value ON set_value.set_id = workout_set.id " +
            "WHERE exercise_id IN (:exerciseIds) AND workout_date < :before AND performed = 1 " +
            "GROUP BY workout_entry.id" +
            ")) WHERE place = 1" +
            ") ORDER BY workout_date DESC, position DESC"
    )
    suspend fun findLatest(exerciseIds: Set<String>, before: String): List<WorkoutEntryRows>

    @Query("DELETE FROM workout WHERE date = :date")
    suspend fun delete(date: String)

    @Query("DELETE FROM workout")
    suspend fun deleteAll()

    @Insert
    suspend fun insert(
        workout: WorkoutRow,
        entries: List<WorkoutEntryRow>,
        sets: List<WorkoutSetRow>,
        values: List<SetValueRow>
    )

    /** Deletes all entries of the Exercise with their Sets, in every Workout. */
    @Query("DELETE FROM workout_entry WHERE exercise_id = :exerciseId")
    suspend fun deleteEntriesOf(exerciseId: String)

    /** Gives all entries of the Exercise [from] to the Exercise [into], in every Workout. */
    @Query("UPDATE workout_entry SET exercise_id = :into WHERE exercise_id = :from")
    suspend fun moveEntries(from: String, into: String)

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

private const val WORKOUTS_WITH_EXERCISE = "SELECT * FROM workout " +
    "WHERE date IN (SELECT workout_date FROM workout_entry WHERE exercise_id = :exerciseId)"
