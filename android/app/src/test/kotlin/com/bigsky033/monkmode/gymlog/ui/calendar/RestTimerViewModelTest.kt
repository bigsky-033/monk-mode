package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.viewModelScope
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.GymLogData
import com.bigsky033.monkmode.gymlog.data.InMemorySettings
import com.bigsky033.monkmode.gymlog.data.RestTimer
import com.bigsky033.monkmode.gymlog.data.SettingsStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.MinutesAndSeconds
import com.bigsky033.monkmode.gymlog.domain.SavedWorkout
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.tick
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import com.bigsky033.monkmode.gymlog.ui.Message
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule

private const val REFUSE_TO_SAVE = "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"

/** The Rest Timer together with the Workouts that it is for. */
@OptIn(ExperimentalCoroutinesApi::class)
class RestTimerViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val settings = SettingsStore(InMemorySettings(), writes)
    private val workouts = WorkoutStore(database, writes, clock)
    private val viewModel by lazy {
        newCalendarViewModel(database, writes, clock, settings = settings)
    }

    private val monday = LocalDate.of(2027, 1, 4)
    private val sunday = monday.minusDays(1)
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Lb)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `Start counts up, and Stop resets it`() = test(ticked(monday)) {
        assertEquals("0:00 stopped", shown())

        viewModel.startRestTimer()
        assertEquals("0:00 runs", shown())
        viewModel.restTimer.first { it?.isRunning == true }
        clock.time = clock.time.plusSeconds(83)
        assertEquals("1:23 runs", shown())
        viewModel.restTimer.first { it?.time == MinutesAndSeconds(1, 23) }

        viewModel.stopRestTimer()
        assertEquals("0:00 stopped", shown())
    }

    @Test
    fun `nothing counts while nobody looks`() = test(ticked(monday)) {
        viewModel.startRestTimer()
        val seen = viewModel.restTimer.first { it?.isRunning == true }

        clock.time = clock.time.plusSeconds(5)
        advanceTimeBy(5_000)
        runCurrent()

        assertEquals(seen, viewModel.restTimer.value)
    }

    @Test
    fun `the last tap counts while the database is busy`() = test(ticked(monday)) {
        rest(seconds = 40)

        whileBusy {
            viewModel.stopRestTimer()
            viewModel.startRestTimer()
        }

        assertEquals("0:00 runs", shown())
    }

    @Test
    fun `both also save what could not be saved before`() = test(ticked(monday)) {
        listOf(viewModel::startRestTimer, viewModel::stopRestTimer).forEach { tap ->
            execute(REFUSE_TO_SAVE)
            viewModel.changeNote(monday, "$tap")
            execute("DROP TRIGGER refuse")

            tap()

            runCurrent()
            writes.run { }
            assertEquals("$tap", workouts.observe(monday).first()?.note)
        }
    }

    @Test
    fun `Finish stops it, and Undo lets it go on`() = test(ticked(monday)) {
        rest(seconds = 40)

        viewModel.finish()
        assertEquals("0:00 stopped", shown())

        clock.time = clock.time.plusSeconds(3)
        viewModel.undo(offered())
        assertEquals("0:43 runs", shown())
    }

    @Test
    fun `it stays stopped when a finished Workout is edited`() = test(ticked(monday)) {
        rest(seconds = 40)
        viewModel.finish()

        viewModel.edit()

        assertEquals("0:00 stopped", shown())
    }

    @Test
    fun `Finish does not stop it while another Workout is in progress`() =
        test(ticked(monday), ticked(sunday)) {
            rest(seconds = 40)
            viewModel.finish()
            assertEquals("0:40 runs", shown())

            viewModel.goTo(sunday).join()
            viewModel.finish()
            assertEquals("0:00 stopped", shown())
        }

    @Test
    fun `deleting the Workout stops it, and Undo lets it go on`() = test(ticked(monday)) {
        rest(seconds = 40)

        viewModel.delete(monday)
        assertEquals("0:00 stopped", shown())

        viewModel.undo(offered())
        assertEquals("0:40 runs", shown())
    }

    @Test
    fun `taking away a Set does not stop it`() = test(ticked(monday)) {
        rest(seconds = 40)

        viewModel.deleteSet(ticked(monday).entries.single().sets.single().id)

        assertEquals("0:40 runs", shown())
    }

    @Test
    fun `what the user did last counts, however long the database takes`() = test(ticked(monday)) {
        val taps = mapOf(
            "Start" to viewModel::startRestTimer,
            "Stop" to viewModel::stopRestTimer,
            "Finish" to { viewModel.finish() },
            "Delete" to { viewModel.delete(monday) },
            "Undo" to { viewModel.undo(offered()) }
        )
        mapOf(
            "Finish, Undo" to "0:40 runs",
            "Finish, Undo, Stop" to "0:00 stopped",
            "Finish, Undo, Start" to "0:00 runs",
            "Finish, Undo, Finish" to "0:00 stopped",
            "Finish, Undo, Finish, Undo" to "0:40 runs",
            "Finish, Undo, Stop, Finish, Undo" to "0:00 stopped",
            "Stop, Finish, Undo" to "0:00 stopped",
            "Start, Finish, Undo" to "0:00 runs",
            "Delete, Undo, Stop" to "0:00 stopped",
            "Finish, Undo, Delete" to "0:00 stopped"
        ).forEach { (order, expected) ->
            rest(seconds = 40)

            whileBusy { order.split(", ").forEach { taps.getValue(it)() } }

            assertEquals(expected, shown(), order)
            if (viewModel.message.value != null) viewModel.undo(offered())
        }
    }

    @Test
    fun `it stops when a forgotten Workout is finished, and Undo lets it go on`() =
        test(ticked(monday)) {
            restAndForget()
            assertEquals(R.string.forgotten_finished, offered().text)
            assertEquals("0:00 stopped", shown())

            viewModel.undo(offered())
            assertEquals("10:00 runs", shown())
        }

    @Test
    fun `it goes on with the second Undo when the first one could not be saved`() =
        test(ticked(monday)) {
            restAndForget()
            val first = offered()
            execute(REFUSE_TO_SAVE)
            viewModel.undo(first)
            assertEquals("0:00 stopped", shown())

            execute("DROP TRIGGER refuse")
            viewModel.undo(viewModel.message.filterNotNull().first { it != first })
            assertEquals("10:00 runs", shown())
        }

    /** Comes back after midnight, ten minutes after the start of the rest. */
    private suspend fun TestScope.restAndForget() {
        clock.time = monday.plusDays(1).atTime(0, 20)
        rest(seconds = 0)
        viewModel.leave()
        clock.time = clock.time.plusMinutes(10)
        assertEquals("10:00 runs", shown())
        viewModel.comeToFront().join()
    }

    @Test
    fun `it stops when an import has replaced the last Workout in progress`() =
        test(ticked(monday)) {
            rest(seconds = 40)
            viewModel.leave()
            import(ticked(sunday))
            comeToNewScreen()
            assertEquals("0:40 runs", shown())

            import(ticked(sunday).finish())
            comeToNewScreen()
            assertEquals("0:00 stopped", shown())
        }

    private suspend fun import(workout: Workout) {
        val backup =
            Backup(listOf(legPress), emptyList(), listOf(SavedWorkout(workout, clock.instant())))
        GymLogData(database, writes, clock).replaceAll(backup) { _, _ -> }
    }

    /** All screens start anew after an import. */
    private suspend fun comeToNewScreen() {
        val new = newCalendarViewModel(database, writes, clock, settings = settings)
        new.comeToFront().join()
        writes.run { }
        new.viewModelScope.coroutineContext.job.cancelAndJoin()
    }

    /** Starts the Rest Timer, and lets this time pass. */
    private fun TestScope.rest(seconds: Long) {
        viewModel.startRestTimer()
        runCurrent()
        clock.time = clock.time.plusSeconds(seconds)
    }

    /** Everything in [change] happens before the database can save any of it. */
    private fun TestScope.whileBusy(change: () -> Unit) {
        val busy = CompletableDeferred<Unit>()
        launch { writes.run { busy.await() } }
        runCurrent()
        change()
        busy.complete(Unit)
    }

    private fun offered(): Message = assertNotNull(viewModel.message.value)

    private suspend fun execute(sql: String) {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    /** What somebody sees who looks at it from now on, after everything is saved. */
    private suspend fun TestScope.shown(): String {
        // Twice, because the end of one write can lead to another
        repeat(2) {
            runCurrent()
            writes.run { }
        }
        val now = RestTimer(settings, workouts, clock).state.first()
        return now.time.text + if (now.isRunning) " runs" else " stopped"
    }

    private fun ticked(date: LocalDate): Workout {
        val sets = legPressToday.entries.single().sets.map { it.copy(id = "set of $date") }
        val entry = legPressToday.entries.single().copy(id = "entry of $date", sets = sets)
        return Workout(date, listOf(entry))
    }

    private val legPressToday = Workout(monday).add(legPress).let {
        val set = it.entries.single().sets.single().id
        it.changeValue(set, legPress.columns.last(), 8).tick(set, legPress)
    }

    /** Runs [test] with the [saved] Workouts, and ends everything that still uses the database. */
    private fun test(vararg saved: Workout, test: suspend TestScope.() -> Unit) = runTest {
        CatalogStore(database, writes).save(legPress).getOrThrow()
        saved.forEach { workouts.edit(it.date) { _ -> it }.getOrThrow() }
        val screen = launch { viewModel.state.collect { } }
        try {
            viewModel.comeToFront().join()
            test()
        } finally {
            screen.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}
