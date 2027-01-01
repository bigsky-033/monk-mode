package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.GymLogData
import com.bigsky033.monkmode.gymlog.data.MergeResult
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.tick
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import com.bigsky033.monkmode.gymlog.ui.Message
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/**
 * While the app slowly moves from Monday to Sunday, the user still changes the Workout of Monday, in one of the ways that
 * have an Undo. Sunday then offers to undo that.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UndoOnAnotherDateTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)
    private val viewModel by lazy { newCalendarViewModel(database, writes, clock) }

    private val monday = LocalDate.of(2027, 1, 4)
    private val sunday = monday.minusDays(1)
    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val hipThrust = newExercise("힙 쓰러스트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val legExtension =
        newExercise("레그 익스텐션", ExerciseType.WeightAndReps, WeightUnit.Lb)

    /** Only the first Set has a tick. */
    private val workout = Workout(monday).add(squat).add(legExtension).let {
        val set = it.entries.first().sets.single().id
        it.changeValue(set, squat.columns.last(), 5).tick(set, squat)
    }
    private val lastEntry = workout.entries.last()

    private val squatDay =
        Routine("squat", "스쿼트 데이", listOf(RoutineEntry("a", hipThrust.id, 3)))

    /** Everything with an Undo. All but the last one take the last entry away. */
    private val changes = mapOf<String, suspend () -> Unit>(
        "Finish" to { viewModel.finish() },
        "Delete the Workout" to { viewModel.delete(monday) },
        "Remove the entry" to { viewModel.removeEntry(lastEntry.id) },
        "Delete its only Set" to { viewModel.deleteSet(lastEntry.sets.single().id) },
        "Swap" to { viewModel.swap(lastEntry.id, hipThrust).join() },
        "Add a Routine" to {
            viewModel.add(RoutineChoice(squatDay, listOf(hipThrust))).join()
        }
    )

    @AfterTest
    fun close() = database.close()

    @Test
    fun `Undo that could not be saved is offered again, until it is`() = onMonday {
        changes.forEach { (name, change) ->
            whileMoving(change)
            val changed = saved(monday)
            assertNotEquals(workout, changed, name)
            refuse()

            var undo = offered()
            repeat(2) {
                val text = undo.text
                undo = undoInVain(undo)
                assertEquals(text, undo.text, name)
                assertEquals(changed, saved(monday), name)
                assertEquals(MergeResult.WorkoutNotSaved, mergeLast(), name)
            }

            accept()
            viewModel.undo(undo)
            assertEquals(workout, saved(monday), name)
            assertNull(viewModel.message.value, name)
            goTo(monday)
        }
    }

    @Test
    fun `Undo changes nothing on the date that is on screen`() =
        onMonday(Workout(sunday).add(squat).add(legExtension)) {
            whileMoving { viewModel.finish() }

            viewModel.undo(offered())

            assertEquals(workout, saved(monday))
            runCurrent()
            val onScreen = viewModel.state.value as CalendarState.Logging
            assertEquals(sunday, onScreen.date)
            assertEquals(listOf(true, false), onScreen.entries.map { it.isOpen })
        }

    @Test
    fun `the user can go back to look, and then still undo it`() = onMonday {
        whileMoving { viewModel.delete(monday) }
        refuse()
        val again = undoInVain(offered())
        accept()

        goTo(monday)
        viewModel.undo(again)

        // Its entry can open a moment after it is there
        val state = viewModel.state.first { state ->
            state is CalendarState.Logging && state.entries.any { it.isOpen }
        } as CalendarState.Logging
        assertEquals(workout.entries, state.entries.map { it.entry })
        assertEquals(listOf(false, true), state.entries.map { it.isOpen })
        assertEquals(workout, saved(monday))
    }

    @Test
    fun `its Exercises are free again when the time of the second Undo is over`() =
        assertFreeAfter { viewModel.closeMessage(it) }

    @Test
    fun `its Exercises are free again when the user leaves`() =
        assertFreeAfter { viewModel.leave() }

    private fun assertFreeAfter(end: (Message) -> Unit) = onMonday {
        whileMoving { viewModel.delete(monday) }
        refuse()
        val again = undoInVain(offered())
        accept()

        end(again)

        assertNull(viewModel.message.value)
        assertGone()
    }

    @Test
    fun `its Exercises are free when the Calendar ends before Undo is saved`() = onMonday {
        whileMoving { viewModel.delete(monday) }

        undoAndEnd(offered())

        assertEquals(workout, saved(monday))
        assertEquals(MergeResult.Merged, mergeLast())
    }

    @Test
    fun `its Exercises are free when the Calendar ends before Undo is refused`() = onMonday {
        whileMoving { viewModel.delete(monday) }
        refuse()

        undoAndEnd(offered())

        assertGone()
    }

    /** The Calendar ends while the database has not brought the Workout back yet. */
    private suspend fun TestScope.undoAndEnd(undo: Message) {
        val slowDatabase = CompletableDeferred<Unit>()
        launch { writes.run { slowDatabase.await() } }
        runCurrent()
        viewModel.undo(undo)
        ViewModelStore().also { it.put("calendar", viewModel) }.clear()
        slowDatabase.complete(Unit)
        writes.run { }
    }

    /** Nothing has the Workout of Monday any more. */
    private suspend fun assertGone() {
        assertNull(saved(monday))
        val backup = GymLogData(database, writes, clock).readAll()
        assertEquals(emptyList(), backup.workouts.map { it.workout.date })
        assertEquals(MergeResult.Merged, mergeLast())
    }

    @Test
    fun `Undo ends when the user starts a new Workout there`() = onMonday {
        whileMoving { viewModel.delete(monday) }
        refuse()
        val again = undoInVain(offered())
        accept()
        goTo(monday)

        viewModel.startEmpty()
        viewModel.state.first { it is CalendarState.Logging }
        assertNull(viewModel.message.value)
        viewModel.undo(again)

        assertEquals(Workout(monday), saved(monday))
    }

    @Test
    fun `Undo never overwrites what is new there, and says so`() = onMonday {
        whileMoving { viewModel.delete(monday) }
        refuse()
        val again = undoInVain(offered())
        accept()
        val new = Workout(monday).add(hipThrust)
        workouts.edit(monday) { new }.getOrThrow()

        viewModel.undo(again)

        assertEquals(new, saved(monday))
        val said = viewModel.message.filterNotNull().first { it != again }
        assertEquals(R.string.forgotten_changed, said.text)
        assertNull(said.undo)
    }

    @Test
    fun `the rest goes on with Undo`() = onMonday {
        viewModel.startRestTimer()
        whileMoving { viewModel.delete(monday) }
        viewModel.restTimer.first { it?.isRunning == false }
        refuse()
        val again = undoInVain(offered())
        accept()

        viewModel.undo(again)

        viewModel.restTimer.first { it?.isRunning == true }
    }

    /** The user does [change] while the app is on its way to Sunday, and then Sunday is on screen. */
    private suspend fun TestScope.whileMoving(change: suspend () -> Unit) {
        val slowDatabase = CompletableDeferred<Unit>()
        launch { writes.run { slowDatabase.await() } }
        runCurrent()
        val moving = viewModel.goTo(sunday)
        runCurrent()
        change()
        slowDatabase.complete(Unit)
        moving.join()
        viewModel.state.first { it is CalendarState.OfDate && it.date == sunday }
    }

    /** The database refuses [undo]. Returns the message that offers it again. */
    private suspend fun undoInVain(undo: Message): Message {
        viewModel.undo(undo)
        return viewModel.message.filterNotNull().first { it != undo }
    }

    private suspend fun goTo(date: LocalDate) {
        viewModel.goTo(date).join()
        viewModel.state.first { it is CalendarState.OfDate && it.date == date }
    }

    private fun offered(): Message = assertNotNull(viewModel.message.value)

    /** The Exercise of the last entry, which only Undo still has. */
    private suspend fun mergeLast() =
        catalog.merge(from = legExtension.id, into = squat.id).getOrThrow()

    private suspend fun saved(date: LocalDate): Workout? {
        writes.run { }
        return workouts.observe(date).first()
    }

    private suspend fun refuse() = execute(
        "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
            "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
    )

    private suspend fun accept() = execute("DROP TRIGGER refuse")

    private suspend fun execute(sql: String) {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    /** Runs [test] with the [workout] on screen, and ends everything that still uses the database. */
    private fun onMonday(onSunday: Workout? = null, test: suspend TestScope.() -> Unit) = runTest {
        listOf(squat, hipThrust, legExtension).forEach { catalog.save(it).getOrThrow() }
        RoutineStore(database, writes).add(squatDay).getOrThrow()
        workouts.edit(sunday) { onSunday }.getOrThrow()
        workouts.edit(monday) { workout }.getOrThrow()
        val screen = launch { viewModel.state.collect { } }
        try {
            viewModel.comeToFront().join()
            viewModel.state.first { it is CalendarState.Logging }
            test()
        } finally {
            screen.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}
