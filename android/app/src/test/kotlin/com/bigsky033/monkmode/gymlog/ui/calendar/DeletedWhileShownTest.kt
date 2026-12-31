package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeNote
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.Channel.Factory.UNLIMITED
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** An Exercise is deleted while a [ShownWorkout] has it. runBlocking has only one thread, like the main one of the app. */
class DeletedWhileShownTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val catalog = CatalogStore(database, writes)
    private val monday = LocalDate.of(2027, 1, 4)
    private val stretching = newExercise("스트레칭", ExerciseType.Done, WeightUnit.Kg)
    private val squat = newExercise("백 스쿼트", ExerciseType.Done, WeightUnit.Kg)

    private val onlySquat = Workout(monday).add(squat)
    private val both = onlySquat.add(stretching)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `it leaves the screen, and nothing else does`() = onScreen(both) { shown ->
        deleteStretching()

        assertEquals(onlySquat, shown.workout.first { it != both })
        assertTrue(shown.save())
        assertEquals(onlySquat, saved())
    }

    @Test
    fun `it also leaves a Workout that cannot be saved, and what was typed there stays`() =
        onScreen(both) { shown ->
            execute(
                "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
                    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
            )
            shown.change { it.changeNote("출장지 헬스장") }
            assertTrue(!shown.save())

            deleteStretching()

            val noted = onlySquat.changeNote("출장지 헬스장")
            assertEquals(noted, shown.workout.first { it?.entries?.size == 1 })
            assertEquals(onlySquat, saved())
            execute("DROP TRIGGER refuse")
            assertTrue(shown.save())
            assertEquals(noted, saved())
        }

    @Test
    fun `a finished Workout with nothing else leaves the screen, too`() {
        val finished = Workout(monday).add(stretching).copy(finished = true)
        onScreen(finished) { shown ->
            deleteStretching()

            assertNull(shown.workout.first { it == null })
            assertTrue(shown.save())
            assertNull(saved())
        }
    }

    @Test
    fun `it does not come back with a Workout from before`() = onScreen(both) { shown ->
        shown.replace(null)
        shown.save()
        deleteStretching()

        shown.replace(both)

        assertEquals(onlySquat, shown.workout.value)
        assertTrue(shown.save())
        assertEquals(onlySquat, saved())
        assertNull(writes.failure.value)
    }

    @Test
    fun `it does not come back with an answer of the database from before`() = onScreen(both) {
        // The main thread of the screen, which takes up its work only when the test says so
        val work = Channel<Runnable>(UNLIMITED)
        val busy = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                work.trySend(block)
            }
        }
        val screen = CoroutineScope(busy + Job())
        val late = ShownWorkout(monday, workouts, screen)
        // Another write is first. Otherwise the answer can be there before anybody has to wait for it.
        val before = CompletableDeferred<Unit>()
        launch(start = CoroutineStart.UNDISPATCHED) { writes.run { before.await() } }
        screen.launch { late.load() }
        work.receive().run()
        before.complete(Unit)
        writes.run { }

        deleteStretching()
        while (screen.coroutineContext.job.children.any()) work.receive().run()

        assertEquals(onlySquat, late.workout.value)
    }

    private suspend fun deleteStretching() {
        val use = catalog.observeUse(stretching.id).first()
        assertEquals(Result.success(true), catalog.delete(stretching.id, confirmed = use))
    }

    /** Runs [test] with the [workout] on screen. */
    private fun onScreen(workout: Workout, test: suspend CoroutineScope.(ShownWorkout) -> Unit) =
        runBlocking {
            listOf(stretching, squat).forEach { catalog.save(it).getOrThrow() }
            workouts.edit(monday) { workout }.getOrThrow()
            val shown = ShownWorkout(monday, workouts, this).apply { load() }
            val following = launch { shown.follow() }
            withTimeout(WAIT_LIMIT) { test(shown) }
            following.cancelAndJoin()
        }

    private suspend fun execute(sql: String) = database.useWriterConnection { it.executeSQL(sql) }

    private suspend fun saved() = workouts.observe(monday).first()
}
