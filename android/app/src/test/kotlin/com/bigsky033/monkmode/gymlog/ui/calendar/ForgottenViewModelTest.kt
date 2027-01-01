package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.hold
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.addSet
import com.bigsky033.monkmode.gymlog.domain.changeNote
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.reopen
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
import kotlin.test.assertSame
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule

private const val REFUSE_TO_SAVE = "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"

/** What the user sees of a Workout that was forgotten on Monday, when the app is opened on another day. */
@OptIn(ExperimentalCoroutinesApi::class)
class ForgottenViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)
    private val savedState = SavedStateHandle()
    private val viewModel by lazy { newCalendarViewModel(database, writes, clock, savedState) }

    private val monday = LocalDate.of(2027, 1, 4)
    private val tuesday = monday.plusDays(1)
    private val wednesday = monday.plusDays(2)
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val legCurl = newExercise("Leg Curl", ExerciseType.WeightAndReps, WeightUnit.Kg)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `it is finished when the app is opened, with a message, and today is on screen`() =
        test(ticked(monday)) {
            open()

            state<CalendarState.NoWorkout>(tuesday)
            assertEquals(R.string.forgotten_finished, offered().text)
            assertEquals(ticked(monday).finish(), saved(monday))
        }

    @Test
    fun `it is also finished when the app was only in the background`() = test {
        clock.time = monday.atTime(18, 0)
        open()
        viewModel.startEmpty()
        state<CalendarState.Logging>(monday)
        viewModel.add(legPress).join()
        val set = saved(monday)!!.entries.single().sets.single().id
        viewModel.changeValue(set, legPress.columns.last(), "8")
        viewModel.tick(set, legPress)
        viewModel.leave()
        assertEquals(false, saved(monday)?.finished)

        clock.time = tuesday.atTime(10, 0)
        open()

        state<CalendarState.NoWorkout>(tuesday)
        assertEquals(R.string.forgotten_finished, offered().text)
        assertEquals(true, saved(monday)?.finished)
    }

    @Test
    fun `it stays as it is while the user only looks at today during a back gesture`() =
        test(ticked(monday)) {
            clock.time = monday.atTime(18, 0)
            open()
            viewModel.leave()
            clock.time = tuesday.atTime(10, 0)

            viewModel.comeInSight()
            state<CalendarState.NoWorkout>(tuesday)
            viewModel.goOutOfSight()

            // Nobody would have seen the message
            assertNull(viewModel.message.value)
            assertEquals(ticked(monday), saved(monday))
            open()
            assertEquals(R.string.forgotten_finished, offered().text)
        }

    @Test
    fun `a Workout that goes on past midnight is on screen, and nothing is said`() =
        test(ticked(monday)) {
            clock.time = monday.atTime(21, 0)
            open()

            val entries = state<CalendarState.Logging>(monday).entries
            assertEquals(ticked(monday).entries, entries.map { it.entry })
            clock.time = tuesday.atTime(1, 0)
            leaveAndOpen()
            runCurrent()
            state<CalendarState.Logging>(monday)
            assertNull(viewModel.message.value)
            assertEquals(ticked(monday), saved(monday))
        }

    @Test
    fun `Undo brings back all of them, and they are not finished again while the app stays open`() {
        val nothingTicked = Workout(tuesday).add(legCurl)
        test(ticked(monday), nothingTicked) {
            clock.time = wednesday.atTime(10, 0)
            open()
            assertEquals(R.string.forgotten_finished_and_deleted, offered().text)
            assertNull(saved(tuesday))

            viewModel.undo(offered())
            assertNull(viewModel.message.value)
            assertEquals(ticked(monday), saved(monday))
            assertEquals(nothingTicked, saved(tuesday))

            clock.time = wednesday.atTime(11, 0)
            leaveAndOpen()
            assertNull(viewModel.message.value)
            // Only yesterday's can go on
            state<CalendarState.Logging>(tuesday)
            assertEquals(ticked(monday), saved(monday))
        }
    }

    @Test
    fun `nothing is said about one with only a note, and it is still in progress on its date`() {
        val noted = Workout(monday).add(legCurl).changeNote("출장지 헬스장")
        test(noted, ticked(monday.minusDays(1))) {
            open()

            assertEquals(R.string.forgotten_finished, offered().text)
            viewModel.closeMessage(offered())
            leaveAndOpen()
            assertNull(viewModel.message.value)

            viewModel.goTo(monday).join()
            state<CalendarState.Logging>(monday)
            assertEquals(noted, saved(monday))
        }
    }

    @Test
    fun `Undo leaves one that was changed meanwhile, says so, and brings back the others`() {
        val nothingTicked = Workout(tuesday).add(legCurl)
        test(ticked(monday), nothingTicked) {
            clock.time = wednesday.atTime(10, 0)
            open()
            workouts.edit(monday) { it?.reopen() }.getOrThrow()

            val undo = offered()
            viewModel.undo(undo)

            assertEquals(nothingTicked, saved(tuesday))
            assertEquals(ticked(monday).finish().reopen(), saved(monday))
            val said = viewModel.message.filterNotNull().first { it != undo }
            assertEquals(R.string.forgotten_changed, said.text)
            assertNull(said.undo)
        }
    }

    @Test
    fun `an Undo that could not be saved is offered again`() = test(ticked(monday)) {
        open()
        val undo = offered()
        execute(REFUSE_TO_SAVE)
        viewModel.undo(undo)
        assertEquals(ticked(monday).finish(), saved(monday))
        assertNotNull(writes.failure.value)

        val again = viewModel.message.filterNotNull().first { it != undo }
        execute("DROP TRIGGER refuse")
        viewModel.undo(again)
        assertEquals(ticked(monday), saved(monday))
    }

    @Test
    fun `its message waits until a newer Undo has ended`() = test {
        workouts.edit(tuesday) { ticked(tuesday) }.getOrThrow()
        open()
        state<CalendarState.Logging>(tuesday)
        viewModel.leave()
        clock.time = monday.atTime(22, 0)
        workouts.edit(monday) { ticked(monday) }.getOrThrow()
        clock.time = tuesday.atTime(10, 0)

        val isFree = hold(writes)
        val opening = viewModel.comeToFront()
        runCurrent()
        viewModel.removeEntry(ticked(tuesday).entries.last().id)
        val ofTuesday = offered()
        isFree.complete(Unit)
        opening.join()

        assertSame(ofTuesday, viewModel.message.value)
        viewModel.undo(ofTuesday)
        assertEquals(ticked(tuesday), saved(tuesday))
        assertEquals(R.string.forgotten_finished, offered().text)
        viewModel.undo(offered())
        assertEquals(ticked(monday), saved(monday))
    }

    @Test
    fun `an Undo that fails at once is offered again, too`() = runTest {
        // Here, everything is done before undo() goes on. On a phone, that is only bad luck.
        val database = inMemoryDatabase(Dispatchers.Unconfined)
        val workouts = WorkoutStore(database, writes, clock)
        val catalog = CatalogStore(database, writes)
        listOf(legPress, legCurl).forEach { catalog.save(it).getOrThrow() }
        workouts.edit(monday) { ticked(monday) }.getOrThrow()
        clock.time = tuesday.atTime(10, 0)
        val viewModel = newCalendarViewModel(database, writes, clock, savedState)
        viewModel.comeToFront().join()
        val undo = assertNotNull(viewModel.message.value)

        // The write that stops the Rest Timer can still be there, and undo() would wait for it
        writes.run { }
        database.useWriterConnection { it.executeSQL(REFUSE_TO_SAVE) }
        viewModel.undo(undo)

        assertNotEquals(undo, assertNotNull(viewModel.message.value))
        viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
        database.close()
    }

    @Test
    fun `the message goes away in the same cases as every other one`() = test(ticked(monday)) {
        listOf(
            { viewModel.leave() },
            { viewModel.startEmpty() },
            { viewModel.closeMessage(offered()) }
        ).forEach { doNext ->
            workouts.edit(monday) { ticked(monday) }
            workouts.edit(tuesday) { null }
            clock.time = clock.time.plusDays(1)
            leaveAndOpen()
            val undo = offered()

            doNext()

            assertNull(viewModel.message.value)
            viewModel.undo(undo)
            assertEquals(ticked(monday).finish(), saved(monday))
        }
    }

    @Test
    fun `the user can go there to look, and then still bring it back`() = test(ticked(monday)) {
        open()
        viewModel.goTo(monday).join()
        state<CalendarState.Reading>(monday)

        viewModel.undo(offered())

        val entries = state<CalendarState.Logging>(monday).entries
        assertEquals(ticked(monday).entries, entries.map { it.entry })
        assertNull(viewModel.message.value)
    }

    @Test
    fun `one that was deleted opens like any other when the user looks at its date`() {
        val nothingTicked = Workout(monday).add(legCurl)
        test(nothingTicked) {
            open()
            viewModel.goTo(monday).join()
            state<CalendarState.NoWorkout>(monday)

            viewModel.undo(offered())

            // It can open a moment after it is there
            val open = EntryState(nothingTicked.entries.single(), legCurl, isOpen = true)
            assertEquals("", state<CalendarState.Logging>(monday).note)
            viewModel.state.first { it is CalendarState.Logging && it.entries == listOf(open) }
        }
    }

    @Test
    fun `Undo ends when the user changes something there`() = test(ticked(monday)) {
        open()
        val undo = offered()
        viewModel.goTo(monday).join()
        state<CalendarState.Reading>(monday)

        viewModel.edit()

        assertNull(viewModel.message.value)
        viewModel.undo(undo)
        assertEquals(ticked(monday).finish().reopen(), saved(monday))
    }

    @Test
    fun `Undo brings back everything but an Exercise that was deleted meanwhile`() =
        test(ticked(monday)) {
            open()
            // Leg Curl has no tick, so only Undo still knows of it
            assertEquals(Result.success(true), catalog.delete(legCurl.id))

            viewModel.undo(offered())

            val others = ticked(monday).entries.filter { it.exerciseId != legCurl.id }
            assertEquals(ticked(monday).copy(entries = others), saved(monday))
            assertNull(writes.failure.value)
        }

    @Test
    fun `the Workout that the user has chosen a moment ago is not finished on screen`() =
        test(ticked(monday)) {
            clock.time = tuesday.atTime(1, 59)
            open()
            // It would be on screen without that, too, but only until 2 o'clock
            viewModel.goTo(tuesday).join()
            viewModel.goTo(monday).join()
            leaveAndOpen(minutes = 3)
            state<CalendarState.Logging>(monday)
            assertNull(viewModel.message.value)
            assertEquals(ticked(monday), saved(monday))

            viewModel.goToToday().join()
            leaveAndOpen(minutes = 3)
            assertEquals(R.string.forgotten_finished, offered().text)
        }

    @Test
    fun `nor is it when the user leaves and is back while the app is still starting`() =
        test(ticked(monday)) {
            clock.time = tuesday.atTime(1, 59)
            open()
            viewModel.goTo(tuesday).join()
            viewModel.goTo(monday).join()
            viewModel.leave()
            clock.time = tuesday.atTime(2, 2)

            val slowDatabase = CompletableDeferred<Unit>()
            launch { writes.run { slowDatabase.await() } }
            runCurrent()
            val restarted = newCalendarViewModel(database, writes, clock, savedState)
            val first = restarted.comeToFront()
            runCurrent()
            restarted.leave()
            val second = restarted.comeToFront()
            runCurrent()
            slowDatabase.complete(Unit)
            joinAll(first, second)

            assertNull(restarted.message.value)
            assertEquals(ticked(monday), saved(monday))
            restarted.viewModelScope.coroutineContext.job.cancelAndJoin()
        }

    @Test
    fun `two checks at once say it only once`() = test(ticked(monday)) {
        // Otherwise the first one could be done before the user leaves, and its message would go with them
        val slowDatabase = CompletableDeferred<Unit>()
        launch { writes.run { slowDatabase.await() } }
        runCurrent()
        val first = viewModel.comeToFront()
        runCurrent()
        viewModel.leave()
        val second = viewModel.comeToFront()
        runCurrent()
        slowDatabase.complete(Unit)
        joinAll(first, second)

        assertEquals(R.string.forgotten_finished, offered().text)
        viewModel.undo(offered())
        assertEquals(ticked(monday), saved(monday))
    }

    /** Leg Press with a Set that is ticked and one that is not, and Leg Curl without a tick. */
    private fun ticked(date: LocalDate) = Workout(
        date,
        example.entries.map { entry ->
            // Each date has its own
            val sets = entry.sets.map { it.copy(id = "$date ${it.id}") }
            entry.copy(id = "$date ${entry.id}", sets = sets)
        }
    )

    private val example = Workout(monday).add(legPress).add(legCurl).let {
        val entry = it.entries.first()
        val set = entry.sets.single().id
        it.changeValue(set, legPress.columns.last(), 8).tick(set, legPress).addSet(entry.id)
    }

    private suspend fun open() = viewModel.comeToFront().join()

    private suspend fun leaveAndOpen(minutes: Long = 0) {
        viewModel.leave()
        clock.time = clock.time.plusMinutes(minutes)
        open()
    }

    private fun offered(): Message = assertNotNull(viewModel.message.value)

    private suspend fun saved(date: LocalDate): Workout? {
        writes.run { }
        return workouts.observe(date).first()
    }

    /** Waits until the [date] is on screen. */
    private suspend inline fun <reified T : CalendarState.OfDate> state(date: LocalDate): T =
        viewModel.state.first { it is T && it.date == date } as T

    private suspend fun execute(sql: String) {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    /**
     * Runs [test] on Tuesday at 10, with the [forgotten] Workouts from Monday at 22, and ends everything that still
     * uses the database.
     */
    private fun test(vararg forgotten: Workout, test: suspend TestScope.() -> Unit) = runTest {
        listOf(legPress, legCurl).forEach { catalog.save(it).getOrThrow() }
        clock.time = monday.atTime(22, 0)
        forgotten.forEach { workouts.edit(it.date) { _ -> it }.getOrThrow() }
        clock.time = tuesday.atTime(10, 0)
        val screen = launch { viewModel.state.collect { } }
        try {
            test()
        } finally {
            screen.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}
