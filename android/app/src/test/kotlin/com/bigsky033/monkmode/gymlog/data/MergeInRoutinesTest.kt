package com.bigsky033.monkmode.gymlog.data

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteException
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.rename
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class MergeInRoutinesTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val routines = RoutineStore(database, writes)
    private val merged = Result.success(MergeResult.Merged)

    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val duplicate = newExercise("back squat", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val deadlift = newExercise("데드리프트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val squatDay = Routine(
        id = "1",
        name = "스쿼트 데이",
        entries = listOf(
            RoutineEntry("a", duplicate.id, 4, "5", "벨트 없이"),
            RoutineEntry("b", deadlift.id, 4, "5"),
            RoutineEntry("c", squat.id, targetReps = "8–12")
        )
    )
    private val deadliftDay = Routine(
        id = "2",
        name = "데드리프트 데이",
        entries = listOf(RoutineEntry("d", deadlift.id, 4), RoutineEntry("e", duplicate.id))
    )

    @AfterTest
    fun close() = database.close()

    @Test
    fun `all Routine Entries belong to the other one, and nothing else about them changes`() =
        runTest {
            saveAll()

            assertEquals(merged, catalog.merge(duplicate.id, squat.id))

            assertEquals(listOf(squatDay.merged(), deadliftDay.merged()), all())
            assertEquals(listOf(squat.id, deadlift.id, squat.id), exerciseIdsOf(all().first()))
        }

    @Test
    fun `refused while a Routine with it is not saved`() = runTest {
        saveAll()
        routines.setUnsaved(deadliftDay)

        val refused = Result.success(MergeResult.RoutineNotSaved)
        assertEquals(refused, catalog.merge(duplicate.id, squat.id))
        assertEquals(listOf(squatDay, deadliftDay), all())

        // The one that stays can be in such a Routine
        routines.edit("2") { deadliftDay }.getOrThrow()
        routines.setUnsaved(Routine("1", "스쿼트 데이", listOf(RoutineEntry("c", squat.id))))
        assertEquals(merged, catalog.merge(duplicate.id, squat.id))
    }

    @Test
    fun `a merge that fails halfway leaves the Routines as they were`() = runTest {
        saveAll()

        listOf("UPDATE ON routine_entry WHEN OLD.id = 'e'", "DELETE ON exercise").forEach { step ->
            execute(
                "CREATE TRIGGER refuse BEFORE $step " +
                    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
            )
            val result = catalog.merge(duplicate.id, squat.id)
            assertTrue(result.exceptionOrNull() is SQLiteException, step)
            assertEquals(listOf(squatDay, deadliftDay), all(), step)
            execute("DROP TRIGGER refuse")
        }

        assertEquals(merged, catalog.merge(duplicate.id, squat.id))
    }

    /** The change comes from a screen that does not know of the merge yet. */
    @Test
    fun `a change that comes after the merge keeps what the merge did`() = runTest {
        saveAll()
        assertEquals(merged, catalog.merge(duplicate.id, squat.id))

        routines.edit("1") { squatDay.rename("맨몸 데이") }.getOrThrow()

        assertEquals(squatDay.rename("맨몸 데이").merged(), all().first())
    }

    private fun Routine.merged() = copy(
        entries = entries.map {
            if (it.exerciseId == duplicate.id) it.copy(exerciseId = squat.id) else it
        }
    )

    private fun exerciseIdsOf(routine: Routine) = routine.entries.map { it.exerciseId }

    private suspend fun saveAll() {
        listOf(squat, duplicate, deadlift).forEach { catalog.save(it).getOrThrow() }
        listOf(squatDay, deadliftDay).forEach { routines.add(it).getOrThrow() }
    }

    private suspend fun all() = routines.observeAll().first()

    private suspend fun execute(sql: String) = database.useWriterConnection { it.executeSQL(sql) }
}
