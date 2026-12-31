package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.GymLogData
import com.bigsky033.monkmode.gymlog.data.MergeResult
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.ExerciseUse
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeNote
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.BusyScreen
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * The user has gone from Monday to Sunday, and a new entry there cannot be saved. Only then, the screen hears that a change
 * of Monday is saved. That says nothing about Sunday.
 */
class LateAnswerForAnotherDateTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val clock = TestClock()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)

    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val legExtension =
        newExercise("레그 익스텐션", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val monday = LocalDate.of(2027, 1, 4)
    private val sunday = monday.minusDays(1)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `the Exercise of the new entry is only merged when that is saved`() = afterLateAnswer {
        assertEquals(MergeResult.WorkoutNotSaved, merge())

        execute("DROP TRIGGER refuse")
        assertTrue(it.save())
        assertEquals(it.workout.value, workouts.observe(sunday).first())
        assertEquals(MergeResult.Merged, merge())
    }

    @Test
    fun `the new entry counts for the question before its Exercise is deleted`() = afterLateAnswer {
        val use = ExerciseUse(workouts = 1, sets = 1)
        assertEquals(use, catalog.observeUse(squat.id).first())

        assertEquals(Result.success(false), catalog.delete(squat.id, ExerciseUse()))
        assertEquals(Result.success(true), catalog.delete(squat.id, confirmed = use))
    }

    @Test
    fun `the new entry is in a Backup`() = afterLateAnswer {
        val backup = GymLogData(database, writes, clock).readAll()

        assertEquals(it.workout.value, backup.workouts.first().workout)
    }

    /** Runs [test] with the Workout of Sunday. */
    private fun afterLateAnswer(test: suspend (ShownWorkout) -> Unit) = runBlocking {
        listOf(squat, legExtension).forEach { catalog.save(it).getOrThrow() }
        listOf(monday, sunday).forEach { date ->
            workouts.edit(date) { Workout(date).add(legExtension) }.getOrThrow()
        }
        val busy = BusyScreen()
        val first = ShownWorkout(monday, workouts, busy.scope).apply { load() }
        // So the way to Sunday begins before the change is saved
        val mayWrite = CompletableDeferred<Unit>()
        launch(start = CoroutineStart.UNDISPATCHED) { writes.run { mayWrite.await() } }
        first.change { it.changeNote("출장지 헬스장") }
        val moving = launch(start = CoroutineStart.UNDISPATCHED) { assertTrue(first.save()) }
        mayWrite.complete(Unit)
        moving.join()

        val second = ShownWorkout(sunday, workouts, this).apply { load() }
        execute(
            "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
                "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
        )
        second.change { it.add(squat) }
        writes.failure.first { it != null }
        busy.catchUp()

        test(second)
    }

    private suspend fun merge() =
        catalog.merge(from = squat.id, into = legExtension.id).getOrThrow()

    private suspend fun execute(sql: String) = database.useWriterConnection { it.executeSQL(sql) }
}
