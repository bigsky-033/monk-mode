package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.reopen
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelTest {
    // Only one thread, like the main thread of the app
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)

    // Lazy, because the main thread is only there when the test runs
    private val viewModel by lazy { newViewModel() }

    private fun newViewModel() = newCalendarViewModel(database, writes, clock)

    private val monday = LocalDate.of(2027, 1, 4)
    private val tuesday = monday.plusDays(1)
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val legCurl = newExercise("Leg Curl", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val treadmill = newExercise("Treadmill", ExerciseType.Cardio, WeightUnit.Kg)
    private val weight = legPress.columns.first()
    private val reps = legPress.columns.last()

    @AfterTest
    fun close() = database.close()

    @Test
    fun `starts a Workout on today`() = onMain {
        clock.time = monday.atTime(18, 0)
        viewModel.comeToFront()
        viewModel.state.first { it is CalendarState.NoWorkout && it.date == monday }

        viewModel.startEmpty()

        viewModel.state.first { it is CalendarState.Logging && it.date == monday }
        assertEquals(Workout(monday), workouts.observe(monday).first())
    }

    @Test
    fun `starts on the new date when midnight has passed on the open screen`() = onMain {
        clock.time = monday.atTime(23, 59)
        viewModel.comeToFront()
        viewModel.state.first { it is CalendarState.NoWorkout && it.date == monday }

        clock.time = tuesday.atTime(0, 1)
        viewModel.startEmpty()

        viewModel.state.first { it is CalendarState.Logging && it.date == tuesday }
        assertNull(workouts.observe(monday).first())
    }

    @Test
    fun `starting never replaces a Workout that is there already`() = onMain {
        val plank = newExercise("Plank", ExerciseType.Time, WeightUnit.Kg)
        catalog.save(plank)
        clock.time = monday.atTime(18, 0)
        viewModel.comeToFront()
        viewModel.state.first { it is CalendarState.NoWorkout && it.date == monday }

        val workout = Workout(monday).add(plank)
        workouts.edit(monday) { workout }
        // The screen does not know of it yet
        viewModel.startEmpty()

        viewModel.state.first { it is CalendarState.Logging && it.date == monday }
        writes.run { }
        assertEquals(workout, workouts.observe(monday).first())
    }

    @Test
    fun `starting never puts a finished Workout back in progress`() = onMain {
        catalog.save(legPress)
        clock.time = monday.atTime(18, 0)
        viewModel.comeToFront()
        viewModel.state.first { it is CalendarState.NoWorkout && it.date == monday }

        val finished = Workout(monday).add(legPress).copy(finished = true)
        workouts.edit(monday) { finished }
        // The screen does not know of it yet
        viewModel.startEmpty()

        val state = viewModel.state.first { it is CalendarState.Reading } as CalendarState.Reading
        assertEquals(finished.entries, state.entries.map { it.entry })
        writes.run { }
        assertEquals(finished, workouts.observe(monday).first())

        // No search waits behind it, to open when the Workout is edited again
        workouts.edit(monday) { it?.reopen() }
        val logging = viewModel.state.first { it is CalendarState.Logging }
        assertFalse((logging as CalendarState.Logging).isAdding)
    }

    @Test
    fun `a Workout stays on the date it started on, also when the app comes to the front`() =
        onMain {
            clock.time = monday.atTime(23, 30)
            viewModel.comeToFront()
            viewModel.state.first { it is CalendarState.NoWorkout && it.date == monday }
            viewModel.startEmpty()
            viewModel.state.first { it is CalendarState.Logging && it.date == monday }

            clock.time = tuesday.atTime(0, 30)
            leaveAndComeBack()
            assertEquals(monday, (viewModel.state.value as CalendarState.Logging).date)

            clock.time = tuesday.atTime(8, 0)
            leaveAndComeBack()
            viewModel.state.first { it is CalendarState.NoWorkout && it.date == tuesday }
        }

    @Test
    fun `an added Exercise opens, and closes the entry before it`() = logging {
        viewModel.add(legPress).join()
        assertEquals(listOf("Leg Press"), openNames())

        viewModel.add(legCurl).join()
        assertEquals(listOf("Leg Curl"), openNames())

        viewModel.open(entries().first().entry.id)
        assertEquals(listOf("Leg Press"), openNames())
    }

    /** The list to choose from can be a moment old. */
    @Test
    fun `an Exercise that was just deleted is not added`() = logging {
        assertEquals(Result.success(true), catalog.delete(treadmill.id))

        viewModel.add(treadmill).join()

        assertEquals(emptyList(), entries())
        viewModel.add(legPress).join()
        assertEquals(listOf("Leg Press"), openNames())
    }

    @Test
    fun `a renamed and hidden Exercise stays in the Workout on screen`() = logging {
        viewModel.add(legPress).join()

        catalog.edit(legPress.id) { it.copy(name = "레그 프레스", hidden = true) }

        viewModel.state.first {
            (it as CalendarState.Logging).entries.map { it.exercise.name } == listOf("레그 프레스")
        }
    }

    @Test
    fun `an entry stays open when its last Set is ticked`() = logging {
        viewModel.add(legPress).join()
        viewModel.add(legCurl).join()
        viewModel.open(entries().first().entry.id)
        val set = entries().first().entry.sets.single()

        viewModel.changeValue(set.id, reps, "8")
        assertTrue(viewModel.tick(set.id, legPress))

        assertEquals(listOf("Leg Press"), openNames())
    }

    @Test
    fun `typed values are saved, and a half-typed number means what is there so far`() = logging {
        viewModel.add(legPress).join()
        val id = entries().single().entry.sets.single().id

        listOf("7", "7,", "7,5").forEach { viewModel.changeValue(id, weight, it) }
        viewModel.changeValue(id, reps, "12")
        assertEquals(PartValues(750, WeightUnit.Kg, 12), savedValues())

        viewModel.changeValue(id, weight, "7.")
        assertEquals(PartValues(700, WeightUnit.Kg, 12), savedValues())

        viewModel.changeValue(id, weight, "")
        viewModel.changeValue(id, reps, "")
        assertEquals(PartValues(null, WeightUnit.Kg, null), savedValues())
    }

    @Test
    fun `speed, minutes and incline are saved, and only the minutes are required`() = logging {
        viewModel.add(treadmill).join()
        val id = entries().single().entry.sets.single().id
        val (speed, minutes, incline) = treadmill.columns

        viewModel.changeValue(id, speed, "8,5")
        viewModel.changeValue(id, incline, "4")
        assertFalse(viewModel.tick(id, treadmill))
        viewModel.changeValue(id, minutes, "12")
        assertTrue(viewModel.tick(id, treadmill))

        assertEquals(PartValues(seconds = 720, speed = 850, incline = 400), savedValues())
    }

    @Test
    fun `switching the unit changes the Workout, but not the Default Unit`() = logging {
        viewModel.add(legPress).join()
        val entry = entries().single().entry
        viewModel.changeValue(entry.sets.single().id, weight, "47.5")

        viewModel.switchUnit(entry.id, weight)

        assertEquals(
            PartValues(10_500, WeightUnit.Lb, originalWeight = 4_750),
            savedValues()
        )
        assertEquals(legPress, catalog.observeAll().first().find { it.id == legPress.id })
    }

    @Test
    fun `switching back restores the original weight, also after the app was closed`() = logging {
        viewModel.add(legPress).join()
        val entry = entries().single().entry
        viewModel.changeValue(entry.sets.single().id, weight, "47.5")
        viewModel.switchUnit(entry.id, weight)
        writes.run { }

        val restarted = newViewModel()
        restarted.comeToFront()
        restarted.state.first { it is CalendarState.Logging }
        restarted.switchUnit(entry.id, weight)

        assertEquals(PartValues(4_750, WeightUnit.Kg), savedValues())
        restarted.viewModelScope.coroutineContext.job.cancelAndJoin()
    }

    @Test
    fun `without reps, a Set is not ticked and the screen is told`() = logging {
        viewModel.add(legPress).join()
        val id = entries().single().entry.sets.single().id

        assertFalse(viewModel.tick(id, legPress))
        viewModel.changeValue(id, reps, "8")
        assertTrue(viewModel.tick(id, legPress))
        assertTrue(entries().single().entry.sets.single().performed)

        viewModel.untick(id)
        assertFalse(entries().single().entry.sets.single().performed)
    }

    @Test
    fun `after a restart, the first entry with something left to do is open`() = logging {
        viewModel.add(legPress).join()
        viewModel.add(legCurl).join()
        writes.run { }

        val restarted = newViewModel()
        restarted.comeToFront()

        val state = restarted.state.first { it is CalendarState.Logging } as CalendarState.Logging
        assertEquals(listOf(true, false), state.entries.map { it.isOpen })
        restarted.viewModelScope.coroutineContext.job.cancelAndJoin()
    }

    @Test
    fun `after a failed write, whatever the user does next saves it`() = logging {
        viewModel.add(legPress).join()
        val entry = entries().single().entry
        val id = entry.sets.single().id
        val nextSteps = listOf(
            { viewModel.changeValue(id, reps, "8") },
            { viewModel.open(entry.id) },
            { viewModel.switchUnit(entry.id, weight) },
            { viewModel.startAdding() },
            { viewModel.leave() },
            { viewModel.comeToFront() }
        )

        nextSteps.forEachIndexed { step, doNext ->
            viewModel.changeValue(id, reps, "${step + 1}")
            savedValues()
            refuseToSave()
            viewModel.changeValue(id, reps, "8")
            assertEquals(step + 1, savedValues()?.reps)

            saveAgain()
            doNext()
            runCurrent()
            assertEquals(8, savedValues()?.reps)
        }
    }

    @Test
    fun `a Workout that could not be saved stays on screen after midnight`() = logging {
        viewModel.add(legPress).join()
        val id = entries().single().entry.sets.single().id
        savedValues()
        refuseToSave()
        viewModel.changeValue(id, reps, "8")

        clock.time = tuesday.atTime(8, 0)
        leaveAndComeBack()
        assertEquals(8, entries().single().entry.sets.single().values.single().reps)

        saveAgain()
        leaveAndComeBack()
        assertEquals(8, savedValues()?.reps)
    }

    @Test
    fun `a Workout that is saved only after midnight goes on`() = logging {
        viewModel.add(legPress).join()
        val id = entries().single().entry.sets.single().id
        savedValues()
        refuseToSave()
        viewModel.changeValue(id, reps, "8")
        writes.run { }
        viewModel.leave()

        clock.time = tuesday.atTime(8, 0)
        saveAgain()
        viewModel.comeToFront().join()

        assertEquals(8, savedValues()?.reps)
        assertEquals(monday, (viewModel.state.value as CalendarState.Logging).date)
    }

    @Test
    fun `a note that is still typed for one date never gets into the Workout of another`() =
        logging {
            viewModel.add(legPress).join()
            val entry = entries().single().entry
            viewModel.changeNote(monday, "출장지 헬스장")
            clock.time = tuesday.atTime(8, 0)
            leaveAndComeBack()
            viewModel.startEmpty()
            viewModel.state.first { it is CalendarState.Logging && it.date == tuesday }

            // For a moment, the fields of Monday can still be on screen
            viewModel.changeNote(monday, "출장지 헬스장 1")
            viewModel.changeNoteOfEntry(entry.id, "벨트 없이")
            viewModel.changeNoteOfSet(entry.sets.single().id, "벨트 없이")

            writes.run { }
            assertEquals(Workout(tuesday), workouts.observe(tuesday).first())
            val saved = workouts.observe(monday).first()
            assertEquals(Workout(monday, listOf(entry), note = "출장지 헬스장"), saved)
        }

    @Test
    fun `an Exercise is used as long as the entry on screen waits to be saved`() = logging {
        refuseToSave()
        viewModel.add(legPress).join()
        writes.failure.first { it != null }
        assertTrue(catalog.observeIsInWorkout(legPress.id).first())
        assertFalse(catalog.observeIsInWorkout(legCurl.id).first())

        // Nobody can save it any more when the screen has ended
        ViewModelStore().apply { put("calendar", viewModel) }.clear()
        assertFalse(catalog.observeIsInWorkout(legPress.id).first())
    }

    private suspend fun leaveAndComeBack() {
        viewModel.leave()
        viewModel.comeToFront().join()
    }

    private suspend fun refuseToSave() = execute(
        "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
            "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
    )

    private suspend fun saveAgain() = execute("DROP TRIGGER refuse")

    private suspend fun execute(sql: String) {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    /** Ends everything that still uses the database, because closing it meanwhile stops the whole test run. */
    private fun onMain(test: suspend TestScope.() -> Unit) = runTest {
        try {
            test()
        } finally {
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }

    /** Runs [test] with an empty Workout on screen. */
    private fun logging(test: suspend TestScope.() -> Unit) = onMain {
        listOf(legPress, legCurl, treadmill).forEach { catalog.save(it).getOrThrow() }
        // The screen keeps the state alive
        val screen = launch { viewModel.state.collect { } }
        viewModel.comeToFront()
        viewModel.state.first { it is CalendarState.NoWorkout }
        viewModel.startEmpty()
        viewModel.state.first { it is CalendarState.Logging }
        test()
        screen.cancel()
    }

    private fun TestScope.entries(): List<EntryState> {
        runCurrent()
        return (viewModel.state.value as CalendarState.Logging).entries
    }

    private fun TestScope.openNames() = entries().filter { it.isOpen }.map { it.exercise.name }

    private suspend fun savedValues(): PartValues? {
        writes.run { }
        return workouts.observe(monday).first()?.entries?.single()?.sets?.single()?.values?.single()
    }
}
