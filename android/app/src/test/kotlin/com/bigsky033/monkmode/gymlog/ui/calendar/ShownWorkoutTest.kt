package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteException
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.addSet
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.BusyScreen
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

/** runBlocking has only one thread, like the main thread of the app, and the database works on others. */
class ShownWorkoutTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val monday = LocalDate.of(2027, 1, 4)
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `a change shows at once, and is saved behind it`() = onScreen { shown ->
        val mayWrite = CompletableDeferred<Unit>()
        launch(start = CoroutineStart.UNDISPATCHED) { writes.run { mayWrite.await() } }

        shown.typeReps(8)

        assertEquals(8, shown.workout.value?.reps?.last())
        assertEquals(listOf(null), saved()?.reps)
        mayWrite.complete(Unit)
        writes.run { }
        assertEquals(shown.workout.value, saved())
    }

    @Test
    fun `quick changes never go back to an older value, and all are saved`() = onScreen { shown ->
        val seen = mutableListOf<Workout?>()
        val watching = launch(start = CoroutineStart.UNDISPATCHED) { shown.workout.toList(seen) }

        repeat(200) { count ->
            shown.typeReps(count)
            if (count % 20 == 19) shown.change { it.addSet(it.entries.single().id) }
            // Now and then, so that writes and what they bring back mix with new changes
            if (count % 3 == 0) yield()
        }
        writes.run { }

        assertEquals(shown.workout.value, saved())
        watching.cancelAndJoin()
        assertEquals((19 until 200 step 20) + 199, saved()?.reps)
        val lastReps = seen.map { it?.reps?.last() ?: -1 }
        assertEquals(lastReps.sorted(), lastReps)
    }

    @Test
    fun `shows what others change`() = onScreen { shown ->
        workouts.edit(monday) { it?.add(legPress) }
        assertEquals(2, shown.workout.first { it?.entries?.size == 2 }?.entries?.size)

        workouts.edit(monday) { null }
        shown.workout.first { it == null }

        // Nothing is left to change
        shown.typeReps(8)
        assertEquals(null, saved())
    }

    @Test
    fun `shows a deleted Workout again when it is brought back`() = onScreen { shown ->
        shown.typeReps(8)
        val onScreen = shown.workout.value

        val deleted = workouts.edit(monday) { null }.getOrThrow()
        shown.workout.first { it == null }
        workouts.edit(monday) { deleted }

        assertEquals(onScreen, shown.workout.first { it != null })
        shown.typeReps(9)
        writes.run { }
        assertEquals(listOf(9), saved()?.reps)
    }

    @Test
    fun `a change that could not be saved is saved with the next one`() = onScreen { shown ->
        refuse("INSERT")
        shown.change { it.addSet(it.entries.single().id) }
        assertTrue(writes.failure.first { it != null } is SQLiteException)
        assertEquals(1, saved()?.reps?.size)

        execute("DROP TRIGGER refuse")
        shown.typeReps(8)
        writes.run { }

        assertEquals(listOf(null, 8), saved()?.reps)
    }

    @Test
    fun `after failed writes, the same input again is saved`() = onScreen { shown ->
        refuse("INSERT")
        repeat(3) { shown.typeReps(8) }
        writes.run { }
        assertEquals(listOf(null), saved()?.reps)

        execute("DROP TRIGGER refuse")
        shown.typeReps(8)
        writes.run { }

        assertEquals(listOf(8), saved()?.reps)
    }

    @Test
    fun `a change during a save does not make it a failed one`() = onScreen { shown ->
        assertTrue(shown.saveAllWithChange())

        assertEquals(listOf(9), saved()?.reps)
    }

    @Test
    fun `a failed save says so, also with a change during it`() = onScreen { shown ->
        refuse("INSERT")
        assertFalse(shown.saveAllWithChange())
        assertEquals(listOf(null), saved()?.reps)

        execute("DROP TRIGGER refuse")
        assertTrue(shown.saveAll())
        assertEquals(listOf(9), saved()?.reps)
    }

    @Test
    fun `a deleted Workout is gone at once, and comes back whole`() = onScreen { shown ->
        shown.typeReps(8)
        val before = shown.workout.value

        shown.replace(null)
        assertEquals(null, shown.workout.value)
        // Nothing is left to change
        assertEquals(null, shown.typeReps(9))
        writes.run { }
        assertEquals(null, saved())

        shown.replace(before)
        assertEquals(before, shown.workout.value)
        writes.run { }
        assertEquals(before, saved())
    }

    @Test
    fun `a Workout that could not be deleted is deleted with the next save`() = onScreen { shown ->
        val before = shown.workout.value
        refuse("DELETE")
        shown.replace(null)
        writes.run { }
        assertEquals(before, saved())

        execute("DROP TRIGGER refuse")
        assertTrue(shown.save())
        assertEquals(null, shown.workout.value)
        assertEquals(null, saved())
    }

    @Test
    fun `a Workout that could not come back is saved with the next save`() = onScreen { shown ->
        val before = shown.workout.value
        shown.replace(null)
        writes.run { }
        refuse("INSERT")
        shown.replace(before)
        writes.run { }
        assertEquals(null, saved())
        assertEquals(before, shown.workout.value)

        execute("DROP TRIGGER refuse")
        assertTrue(shown.save())
        assertEquals(before, saved())
    }

    @Test
    fun `a change is saved also when the screen has just been left`() = onScreen {
        val screen = CoroutineScope(coroutineContext + Job())
        val shown = ShownWorkout(monday, workouts, screen).apply { load() }
        screen.coroutineContext[Job]?.cancel()

        shown.typeReps(8)
        writes.run { }

        assertEquals(listOf(8), saved()?.reps)
    }

    @Test
    fun `a change is saved, also when the screen does not know of a merge yet`() = onScreen {
        val legExtension =
            newExercise("Leg extension", ExerciseType.WeightAndReps, WeightUnit.Lb)
        val catalog = CatalogStore(database, writes)
        catalog.save(legExtension).getOrThrow()
        val late = ShownWorkout(monday, workouts, this).apply { load() }

        catalog.merge(from = legPress.id, into = legExtension.id).getOrThrow()
        assertEquals(legPress.id, late.workout.value?.entries?.single()?.exerciseId)
        late.typeReps(8)

        assertTrue(late.save())
        assertEquals(listOf(8), saved()?.reps)
        assertEquals(legExtension.id, saved()?.entries?.single()?.exerciseId)
        // Now it knows
        val following = launch { late.follow() }
        assertEquals(saved(), late.workout.first { it == saved() })
        following.cancelAndJoin()
    }

    @Test
    fun `a screen that hears of a merge late saves nothing older over a change`() = onScreen {
        val legExtension =
            newExercise("Leg extension", ExerciseType.WeightAndReps, WeightUnit.Lb)
        val catalog = CatalogStore(database, writes)
        catalog.save(legExtension).getOrThrow()
        val late = ShownWorkout(monday, workouts, this).apply { load() }

        catalog.merge(from = legPress.id, into = legExtension.id).getOrThrow()
        workouts.edit(monday) { it?.add(legExtension) }.getOrThrow()
        val newer = saved()
        val following = launch { late.follow() }

        // Until it shows the change, and has saved whatever it wants to save
        repeat(3) {
            yield()
            writes.run { }
        }
        assertEquals(newer, saved())
        assertEquals(newer, late.workout.first { it == newer })
        following.cancelAndJoin()
    }

    @Test
    fun `shows a merge, also when it hears last that its own change is saved`() = onScreen {
        val legExtension =
            newExercise("Leg extension", ExerciseType.WeightAndReps, WeightUnit.Lb)
        val catalog = CatalogStore(database, writes)
        catalog.save(legExtension).getOrThrow()
        val screen = BusyScreen()
        val late = ShownWorkout(monday, workouts, screen.scope).apply { load() }

        catalog.merge(from = legPress.id, into = legExtension.id).getOrThrow()
        late.typeReps(8)
        // This waits until the change is saved, but the screen has not heard of that yet
        late.load()
        screen.catchUp()

        assertEquals(legExtension.id, late.workout.value?.entries?.single()?.exerciseId)
        assertEquals(saved(), late.workout.value)
    }

    /** Runs [test] with a Workout on screen that has one entry with one empty Set. */
    private fun onScreen(test: suspend CoroutineScope.(ShownWorkout) -> Unit) = runBlocking {
        CatalogStore(database, writes).save(legPress).getOrThrow()
        workouts.edit(monday) { Workout(monday).add(legPress) }
        val shown = ShownWorkout(monday, workouts, this).apply { load() }
        val following = launch { shown.follow() }
        test(shown)
        following.cancelAndJoin()
    }

    private fun ShownWorkout.typeReps(reps: Int) = change { workout ->
        val set = workout.entries.single().sets.last()
        workout.changeValue(set.id, legPress.columns.last(), reps)
    }

    /** Types again while the first number is being saved. */
    private suspend fun ShownWorkout.saveAllWithChange() = coroutineScope {
        val mayWrite = CompletableDeferred<Unit>()
        launch(start = CoroutineStart.UNDISPATCHED) { writes.run { mayWrite.await() } }
        typeReps(8)
        val isSaved = async(start = CoroutineStart.UNDISPATCHED) { saveAll() }
        typeReps(9)
        mayWrite.complete(Unit)
        isSaved.await()
    }

    private suspend fun refuse(write: String) = execute(
        "CREATE TRIGGER refuse BEFORE $write ON workout " +
            "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
    )

    private suspend fun execute(sql: String) = database.useWriterConnection { it.executeSQL(sql) }

    private suspend fun saved() = workouts.observe(monday).first()

    private val Workout.reps get() = entries.single().sets.map { it.values.single().reps }
}
