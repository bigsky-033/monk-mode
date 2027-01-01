package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.R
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
import com.bigsky033.monkmode.gymlog.domain.changeLabel
import com.bigsky033.monkmode.gymlog.domain.changeNoteOfEntry
import com.bigsky033.monkmode.gymlog.domain.changeNoteOfSet
import com.bigsky033.monkmode.gymlog.domain.changeType
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.removeSet
import com.bigsky033.monkmode.gymlog.domain.reopen
import com.bigsky033.monkmode.gymlog.domain.switchUnit
import com.bigsky033.monkmode.gymlog.domain.tick
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import com.bigsky033.monkmode.gymlog.ui.Message
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** What removes something from the Workout on screen, and how it comes back. */
@OptIn(ExperimentalCoroutinesApi::class)
class FinishViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)
    private val viewModel by lazy { newCalendarViewModel(database, writes, clock) }

    private val monday = LocalDate.of(2027, 1, 4)
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val legCurl = newExercise("Leg Curl", ExerciseType.WeightAndReps, WeightUnit.Kg)

    /** Leg Press with a switched weight, one Set with a tick and one without, and Leg Curl without a tick. */
    private val workout = Workout(monday).add(legPress).add(legCurl).let {
        val entry = it.entries.first()
        val set = entry.sets.single().id
        val (weight, reps) = legPress.columns
        it.changeValue(set, weight, 10_000).changeValue(set, reps, 8)
            .switchUnit(entry.id, weight).tick(set, legPress).addSet(entry.id)
    }
    private val tickedSet = workout.entries.first().sets.first().id

    @AfterTest
    fun close() = database.close()

    @Test
    fun `Finish shows what was ticked for reading, and says so`() = onScreen(workout) {
        viewModel.finish()

        assertEquals(workout.finish().entries, reading().entries.map { it.entry })
        assertEquals(R.string.finish_done, viewModel.message.value?.text)
        assertEquals(workout.finish(), saved())
    }

    @Test
    fun `without a tick, Finish changes nothing and only says so`() {
        val nothingTicked = Workout(monday).add(legPress)
        onScreen(nothingTicked) {
            viewModel.finish()

            assertEquals(R.string.finish_nothing_ticked, offered().text)
            assertEquals(nothingTicked.entries, logging().entries.map { it.entry })
            assertEquals(nothingTicked, saved())
        }
    }

    @Test
    fun `Finish asks only for a missing number in a ticked Set that is on screen`() =
        onScreen(workout) {
            var isMissing = true
            val sets = workout.entries.first().sets
            sets.forEach { viewModel.showFields(it.id) { isMissing } }

            assertFalse(viewModel.finish())
            assertEquals(R.string.finish_number_missing, offered().text)
            assertEquals(workout, saved())

            isMissing = false
            assertTrue(viewModel.finish())
            viewModel.undo(offered())

            isMissing = true
            viewModel.hideFields(tickedSet)
            assertTrue(viewModel.finish())
            assertEquals(workout.finish(), saved())
        }

    @Test
    fun `Undo brings back the Workout as it was, with the same entry open`() = onScreen(workout) {
        viewModel.open(workout.entries.last().id)
        viewModel.finish()

        viewModel.undo(offered())

        assertEquals(workout.entries, logging().entries.map { it.entry })
        assertEquals(listOf(false, true), logging().entries.map { it.isOpen })
        assertNull(viewModel.message.value)
        assertEquals(workout, saved())
    }

    @Test
    fun `a second tap on Finish does not change what Undo brings back`() = onScreen(workout) {
        repeat(2) { viewModel.finish() }

        viewModel.undo(offered())

        assertEquals(workout, saved())
    }

    @Test
    fun `a second tap on Undo does nothing`() = onScreen(workout) {
        viewModel.finish()
        val undo = offered()

        viewModel.undo(undo)
        viewModel.untick(tickedSet)
        viewModel.undo(undo)

        assertEquals(
            listOf(false, false),
            logging().entries.first().entry.sets.map {
                it.performed
            }
        )
    }

    @Test
    fun `the next change takes Undo away, and stays`() = onScreen(workout) {
        viewModel.finish()
        val undo = offered()

        viewModel.add(legCurl).join()
        assertNull(viewModel.message.value)
        viewModel.undo(undo)

        val names = logging().entries.map { it.exercise.name }
        assertEquals(listOf("Leg Press", "Leg Curl"), names)
        assertEquals(false, saved()?.finished)
    }

    @Test
    fun `Edit opens the logging view again, with everything that was ticked`() = onScreen(workout) {
        viewModel.open(workout.entries.last().id)
        viewModel.finish()
        val undo = offered()

        viewModel.edit()

        assertEquals(workout.finish().reopen(), saved())
        // The entry that was open is gone
        assertEquals(listOf(true), logging().entries.map { it.isOpen })
        assertNull(viewModel.message.value)
        viewModel.undo(undo)
        assertEquals(1, logging().entries.size)
    }

    @Test
    fun `a quick tap in the logging view right after Finish changes nothing`() = onScreen(workout) {
        viewModel.finish()
        val undo = offered()

        viewModel.addSet(workout.entries.first().id)
        viewModel.switchUnit(workout.entries.first().id, legPress.columns.first())
        viewModel.changeValue(tickedSet, legPress.columns.last(), "9")
        viewModel.untick(tickedSet)
        viewModel.swap(workout.entries.first().id, legCurl).join()

        assertEquals(workout.finish(), saved())
        assertEquals(undo, viewModel.message.value)
    }

    @Test
    fun `Undo ends when the user leaves the screen, but not when the phone is turned`() =
        onScreen(workout) {
            viewModel.finish()
            viewModel.comeToFront().join()
            assertNotNull(viewModel.message.value)

            viewModel.leave()
            assertNull(viewModel.message.value)
        }

    @Test
    fun `whatever Undo would bring back keeps its type, for as long as Undo is offered`() =
        onScreen(workout) {
            // Leg Curl has no tick. So after Finish, only Undo knows of it.
            viewModel.finish()
            assertEquals(workout.finish(), saved())

            val asTime = catalog.edit(legCurl.id) {
                it.changeType(ExerciseType.Time, WeightUnit.Kg)
            }
            assertTrue(asTime.isFailure)

            viewModel.undo(offered())
            assertEquals(workout, saved())
            assertEquals("Leg Curl", logging().entries.last().exercise.name)
        }

    @Test
    fun `Undo brings back everything but an Exercise that was deleted meanwhile`() =
        onScreen(workout) {
            viewModel.finish()
            saved()
            assertEquals(Result.success(true), catalog.delete(legCurl.id))

            viewModel.undo(offered())

            assertEquals(workout.copy(entries = workout.entries.take(1)), saved())
            assertNull(writes.failure.value)
        }

    @Test
    fun `its Exercises are free again when the time of Undo is over`() =
        assertFreeAfter { closeMessage(offered()) }

    @Test
    fun `its Exercises are free again when the user leaves`() = assertFreeAfter { leave() }

    @Test
    fun `its Exercises are free again after the next change`() = assertFreeAfter {
        add(legPress).join()
    }

    @Test
    fun `its Exercises are free again when Android ends the screen`() = assertFreeAfter {
        ViewModelStore().also { it.put("calendar", this) }.clear()
    }

    private fun assertFreeAfter(end: suspend CalendarViewModel.() -> Unit) = onScreen(workout) {
        viewModel.finish()
        saved()
        assertTrue(catalog.observeIsInWorkout(legCurl.id).first())

        viewModel.end()

        saved()
        assertFalse(catalog.observeIsInWorkout(legCurl.id).first())
        assertTrue(catalog.observeIsInWorkout(legPress.id).first())
        assertEquals(Result.success(true), catalog.delete(legCurl.id))
    }

    @Test
    fun `an open search does not wait behind the reading view`() = onScreen(workout) {
        viewModel.startAdding()
        viewModel.finish()

        viewModel.undo(offered())

        assertEquals(false, logging().isAdding)
    }

    @Test
    fun `a Finish that could not be saved can be undone, and is saved later`() = onScreen(workout) {
        refuse("INSERT")
        viewModel.finish()
        assertEquals(workout, saved())
        assertEquals(workout.finish().entries, reading().entries.map { it.entry })

        // The Workout is still there as it was, so this needs no write
        viewModel.undo(offered())
        assertEquals(workout, saved())

        viewModel.finish()
        saveAgain()
        viewModel.leave()
        assertEquals(workout.finish(), saved())
    }

    @Test
    fun `an Undo that could not be saved stays on screen, and is saved later`() =
        onScreen(workout) {
            viewModel.finish()
            saved()
            refuse("INSERT")

            viewModel.undo(offered())
            assertEquals(workout.finish(), saved())
            assertEquals(workout.entries, logging().entries.map { it.entry })
            // The Exercise counts as used, although only the Workout on screen has it
            assertEquals(true, catalog.observeIsInWorkout(legCurl.id).first())

            saveAgain()
            viewModel.leave()
            assertEquals(workout, saved())
        }

    @Test
    fun `a deleted Workout comes back with Undo, in progress as well as finished`() =
        onScreen(workout) {
            viewModel.open(workout.entries.last().id)
            viewModel.delete(monday)
            assertEquals(monday, assertIs<CalendarState.NoWorkout>(state()).date)
            assertEquals(R.string.delete_done, viewModel.message.value?.text)
            assertNull(saved())

            viewModel.undo(offered())
            assertEquals(listOf(false, true), logging().entries.map { it.isOpen })
            assertEquals(workout, saved())

            viewModel.finish()
            viewModel.delete(monday)
            assertNull(saved())
            viewModel.undo(offered())
            assertEquals(workout.finish(), saved())
        }

    @Test
    fun `a deleted Set comes back with Undo, with its label and note`() {
        val labeled = workout.changeLabel(tickedSet, "와이드", emptyList())
            .changeNoteOfSet(tickedSet, "벨트 없이")
        onScreen(labeled) {
            viewModel.deleteSet(tickedSet)
            assertEquals(R.string.logging_set_deleted, offered().text)
            assertEquals(labeled.removeSet(tickedSet), saved())

            val undo = offered()
            // The second of two quick taps
            viewModel.deleteSet(tickedSet)
            assertEquals(undo, offered())
            viewModel.undo(undo)
            assertEquals(labeled, saved())
        }
    }

    @Test
    fun `the only Set of an entry takes the entry with it, and Undo opens it again`() {
        val noted = workout.changeNoteOfEntry(workout.entries.last().id, "천천히 내려가기")
        val onlySet = noted.entries.last().sets.single().id
        onScreen(noted) {
            viewModel.open(noted.entries.last().id)

            viewModel.deleteSet(onlySet)
            assertEquals(R.string.logging_entry_removed, offered().text)
            assertEquals(noted.entries.take(1), saved()?.entries)
            assertEquals(listOf(true), logging().entries.map { it.isOpen })

            viewModel.undo(offered())
            assertEquals(listOf(false, true), logging().entries.map { it.isOpen })
            assertEquals(noted, saved())
        }
    }

    @Test
    fun `deletes only the date that the user was asked about`() = onScreen(workout) {
        viewModel.delete(monday.plusDays(1))

        assertEquals(workout, saved())
        assertNull(viewModel.message.value)
    }

    @Test
    fun `Undo never takes away a Workout that was started after the deleted one`() =
        onScreen(workout) {
            viewModel.delete(monday)
            val undo = offered()
            assertEquals(monday, assertIs<CalendarState.NoWorkout>(state()).date)

            viewModel.startEmpty()
            assertNull(viewModel.message.value)
            viewModel.state.first { it is CalendarState.Logging }
            viewModel.undo(undo)

            assertEquals(Workout(monday), saved())
        }

    @Test
    fun `Undo brings back what was on screen, also when that had not been saved`() =
        onScreen(workout) {
            refuse("INSERT")
            viewModel.changeValue(tickedSet, legPress.columns.last(), "12")
            assertEquals(workout, saved())
            saveAgain()

            viewModel.delete(monday)
            assertNull(saved())
            viewModel.undo(offered())

            assertEquals(workout.changeValue(tickedSet, legPress.columns.last(), 12), saved())
        }

    @Test
    fun `a Workout that could not be deleted does not come back when a new one starts`() =
        onScreen(workout) {
            refuse("DELETE")
            viewModel.delete(monday)
            assertEquals(workout, saved())

            // Still not possible, so nothing starts
            viewModel.startEmpty()
            assertEquals(workout, saved())
            assertEquals(monday, assertIs<CalendarState.NoWorkout>(state()).date)

            saveAgain()
            viewModel.startEmpty()
            viewModel.state.first { it is CalendarState.Logging }
            assertEquals(Workout(monday), saved())
        }

    @Test
    fun `a deletion that could not be saved is not lost when a new day starts`() =
        onScreen(workout) {
            val tuesday = monday.plusDays(1)
            refuse("DELETE")
            viewModel.delete(monday)
            assertEquals(workout, saved())

            clock.time = clock.time.plusDays(1)
            viewModel.startEmpty()
            saved()
            assertEquals(monday, assertIs<CalendarState.NoWorkout>(state()).date)
            assertNull(workouts.observe(tuesday).first())

            saveAgain()
            viewModel.startEmpty()
            viewModel.state.first { it is CalendarState.Logging }
            assertNull(saved())
            assertEquals(Workout(tuesday), workouts.observe(tuesday).first())
        }

    private fun offered(): Message = assertNotNull(viewModel.message.value)

    private suspend fun refuse(write: String) = execute(
        "CREATE TRIGGER refuse BEFORE $write ON workout " +
            "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
    )

    private suspend fun saveAgain() = execute("DROP TRIGGER refuse")

    private suspend fun execute(sql: String) {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    private suspend fun saved(): Workout? {
        writes.run { }
        return workouts.observe(monday).first()
    }

    private fun TestScope.logging() = state() as CalendarState.Logging

    private fun TestScope.reading() = state() as CalendarState.Reading

    private fun TestScope.state(): CalendarState {
        runCurrent()
        return viewModel.state.value
    }

    /** Runs [test] with [workout] on screen, and ends everything that still uses the database. */
    private fun onScreen(workout: Workout, test: suspend TestScope.() -> Unit) = runTest {
        listOf(legPress, legCurl).forEach { catalog.save(it).getOrThrow() }
        workouts.edit(monday) { workout }.getOrThrow()
        val screen = launch { viewModel.state.collect { } }
        try {
            viewModel.comeToFront()
            viewModel.state.first { it is CalendarState.Logging }
            test()
        } finally {
            screen.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}
