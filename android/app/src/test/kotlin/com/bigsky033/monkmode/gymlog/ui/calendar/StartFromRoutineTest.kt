package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.viewModelScope
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.data.tables
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.changeTargetSets
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import com.bigsky033.monkmode.gymlog.ui.Message
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule

@OptIn(ExperimentalCoroutinesApi::class)
class StartFromRoutineTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)
    private val routines = RoutineStore(database, writes)
    private val viewModel by lazy { newCalendarViewModel(database, writes, clock) }

    private val monday = LocalDate.of(2027, 1, 4)
    private val sunday = monday.minusDays(1)
    private val airSquat = newExercise("에어 스쿼트", ExerciseType.Reps, WeightUnit.Kg)
    private val wallSit = newExercise("월 싯", ExerciseType.Time, WeightUnit.Kg).copy(hidden = true)
    private val bodyweightDay = Routine(
        id = "C",
        name = "맨몸 데이",
        entries = listOf(
            RoutineEntry("a", airSquat.id, 4, "20–25", "천천히 내려가기"),
            RoutineEntry("b", wallSit.id, targetReps = "45–60"),
            RoutineEntry("c", airSquat.id)
        )
    )
    private val emptyDay = Routine("A", "스쿼트 데이")

    @AfterTest
    fun close() = database.close()

    @Test
    fun `a date without a Workout has all Routines, in the order of the user`() = onMonday {
        assertEquals(listOf("맨몸 데이", "스쿼트 데이"), offered().map { it.routine.name })
        assertEquals(listOf(airSquat, wallSit), offered().first().exercises)

        routines.move(emptyDay.id, places = -1).getOrThrow()

        viewModel.state.first {
            it is CalendarState.NoWorkout && it.routines.first().routine == emptyDay
        }
    }

    @Test
    fun `one tap starts the Workout, and the first entry is open`() = onMonday {
        viewModel.start(offered().first())

        val state = logging()
        assertEquals(listOf(airSquat, wallSit, airSquat), state.entries.map { it.exercise })
        assertEquals(listOf(true, false, false), state.entries.map { it.isOpen })
        val saved = assertNotNull(saved())
        assertEquals(state.entries.map { it.entry }, saved.entries)
        assertEquals(listOf(4, null, null), saved.entries.map { it.targetSets })
        assertEquals(R.string.calendar_started, message().text)
    }

    @Test
    fun `Undo removes the Workout, and nothing stays of it`() = onMonday {
        val before = rowsOfWorkouts()
        viewModel.start(offered().first())
        logging()

        viewModel.undo(message())

        viewModel.state.first { it is CalendarState.NoWorkout }
        assertNull(saved())
        assertNull(viewModel.message.value)
        assertEquals(before, rowsOfWorkouts())
    }

    @Test
    fun `Undo ends with the next change`() = onMonday {
        viewModel.start(offered().first())
        val undo = logging().let { message() }

        viewModel.changeNote(monday, "출장지 헬스장")
        assertNull(viewModel.message.value)
        viewModel.undo(undo)

        assertEquals("출장지 헬스장", saved()?.note)
    }

    @Test
    fun `the Rest Timer stops when Undo removes the Workout`() = onMonday {
        viewModel.start(offered().first())
        logging()
        viewModel.startRestTimer()
        viewModel.restTimer.first { it?.isRunning == true }

        viewModel.undo(message())

        viewModel.restTimer.first { it?.isRunning == false }
    }

    @Test
    fun `a Routine is used as the user has left it, also when that could not be saved`() =
        onMonday {
            routines.setUnsaved(bodyweightDay.changeTargetSets("a", 5))
            viewModel.state.first {
                it is CalendarState.NoWorkout &&
                    it.routines.first().routine.entries.first().targetSets == 5
            }

            viewModel.start(offered().first())

            logging()
            assertEquals(5, saved()?.entries?.first()?.targetSets)
        }

    @Test
    fun `without entries, it starts an empty Workout`() = onMonday {
        viewModel.start(offered().last())

        assertEquals(emptyList(), logging().entries)
        assertEquals(Workout(monday), saved())
    }

    @Test
    fun `it starts on the new date when midnight has passed on the open screen`() = onMonday {
        val choice = offered().first()
        clock.time = monday.plusDays(1).atTime(0, 1)

        viewModel.start(choice)

        viewModel.state.first { it is CalendarState.Logging && it.date == monday.plusDays(1) }
        assertNull(saved())
        assertEquals(3, saved(monday.plusDays(1))?.entries?.size)
    }

    @Test
    fun `it starts on the past date that the user has chosen`() = onMonday {
        viewModel.goTo(sunday).join()
        val choice = offered().first()

        viewModel.start(choice)

        assertEquals(sunday, logging().date)
        assertNull(saved())
        assertEquals(3, saved(sunday)?.entries?.size)
    }

    /** It could not be read, so the screen does not know of it. */
    @Test
    fun `it never replaces a Workout that is there already`() = onMonday {
        val choice = offered().first()
        listOf(false, true).forEach { finished ->
            val there = Workout(monday, finished = finished, note = "출장지 헬스장")
            val slowDatabase = CompletableDeferred<Unit>()
            launch { writes.run { slowDatabase.await() } }
            runCurrent()
            launch { workouts.edit(monday) { there } }
            runCurrent()

            viewModel.start(choice)
            slowDatabase.complete(Unit)

            viewModel.state.first { it is CalendarState.OfDate && it !is CalendarState.NoWorkout }
            assertEquals(there, saved())
            assertNull(viewModel.message.value)
            workouts.edit(monday) { null }.getOrThrow()
            viewModel.state.first { it is CalendarState.NoWorkout }
        }
    }

    @Test
    fun `the second of two quick taps starts nothing more`() = onMonday {
        val choice = offered().first()
        viewModel.start(choice)
        viewModel.start(choice)

        assertEquals(3, logging().entries.size)
        assertEquals(3, saved()?.entries?.size)
    }

    @Test
    fun `a tap during a slow move to another date starts it here, and Undo removes it`() =
        onMonday {
            val choice = offered().first()
            val slowDatabase = CompletableDeferred<Unit>()
            launch { writes.run { slowDatabase.await() } }
            runCurrent()
            viewModel.goTo(sunday)
            runCurrent()

            viewModel.start(choice)
            runCurrent()
            slowDatabase.complete(Unit)

            assertEquals(monday, logging().date)
            assertEquals(3, saved()?.entries?.size)
            viewModel.undo(message())
            assertNull(saved())
            assertNull(saved(sunday))
        }

    @Test
    fun `whoever goes to another date before it has started starts nothing`() = onMonday {
        val choice = offered().first()
        val slowDatabase = CompletableDeferred<Unit>()
        launch { writes.run { slowDatabase.await() } }
        runCurrent()

        viewModel.start(choice)
        runCurrent()
        val moving = viewModel.goTo(sunday)
        slowDatabase.complete(Unit)
        moving.join()

        viewModel.state.first { it is CalendarState.NoWorkout && it.date == sunday }
        assertNull(saved())
        assertNull(saved(sunday))
        assertNull(viewModel.message.value)
    }

    @Test
    fun `another Routine comes below, its first entry opens, and Undo takes only that one away`() =
        onMonday {
            viewModel.start(offered().first())
            val before = logging().entries

            viewModel.add(logging().routines.first()).join()

            val after = logging { it.size > 3 }
            assertEquals(before.map { it.entry }, after.take(3).map { it.entry })
            assertEquals(before.map { it.exercise }, after.drop(3).map { it.exercise })
            assertEquals(listOf(3), after.indices.filter { after[it].isOpen })
            assertEquals(after.map { it.entry }, saved()?.entries)
            assertEquals(R.string.logging_routine_added, message().text)

            viewModel.undo(message())

            assertEquals(before, logging { it.size == 3 && it.first().isOpen })
            assertEquals(before.map { it.entry }, saved()?.entries)
        }

    @Test
    fun `a Routine without entries adds nothing, and says nothing`() = onMonday {
        viewModel.start(offered().first())
        val undo = logging().let { message() }

        viewModel.add(logging().routines.last()).join()

        assertEquals(undo, viewModel.message.value)
        assertEquals(3, saved()?.entries?.size)
    }

    @Test
    fun `nothing is added to a finished Workout`() = onMonday {
        val finished = Workout(monday, finished = true, note = "출장지 헬스장")
        val choice = offered().first()
        workouts.edit(monday) { finished }.getOrThrow()
        viewModel.state.first { it is CalendarState.Reading }

        viewModel.add(choice).join()

        assertEquals(finished, saved())
        assertNull(viewModel.message.value)
    }

    @Test
    fun `a start that could not be saved is saved with the next change`() = onMonday {
        execute(
            "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
                "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
        )
        viewModel.start(offered().first())
        val entries = logging().entries.map { it.entry }
        writes.failure.first { it != null }
        assertNull(saved())
        // Meanwhile, its Routine is deleted
        routines.delete(bodyweightDay.id).getOrThrow()
        execute("DROP TRIGGER refuse")

        viewModel.changeNote(monday, "출장지 헬스장")

        val withoutLink = entries.map { it.copy(routineId = null) }
        assertEquals(Workout(monday, withoutLink, note = "출장지 헬스장"), saved())
        viewModel.state.first { state ->
            state is CalendarState.Logging && state.entries.all { it.entry.routineId == null }
        }
    }

    private fun offered() = assertIs<CalendarState.NoWorkout>(viewModel.state.value).routines

    private suspend fun logging() =
        viewModel.state.first { it is CalendarState.Logging } as CalendarState.Logging

    private suspend fun logging(isReady: (List<EntryState>) -> Boolean): List<EntryState> =
        viewModel.state.mapNotNull { (it as? CalendarState.Logging)?.entries }.first(isReady)

    private suspend fun message(): Message = assertNotNull(viewModel.message.first { it != null })

    private suspend fun saved(date: LocalDate = monday): Workout? {
        writes.run { }
        return workouts.observe(date).first()
    }

    private suspend fun rowsOfWorkouts(): Map<String, *> {
        writes.run { }
        return database.tables().filterKeys { it.startsWith("workout") || it == "set_value" }
    }

    private suspend fun execute(sql: String) {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    /** Runs [test] with no Workout on screen, and ends everything that still uses the database. */
    private fun onMonday(test: suspend TestScope.() -> Unit) = runTest {
        listOf(airSquat, wallSit).forEach { catalog.save(it).getOrThrow() }
        listOf(bodyweightDay, emptyDay).forEach { routines.add(it).getOrThrow() }
        clock.time = monday.atTime(18, 0)
        val screen = launch { viewModel.state.collect { } }
        val timer = launch { viewModel.restTimer.collect { } }
        try {
            viewModel.comeToFront().join()
            viewModel.state.first { it is CalendarState.NoWorkout }
            test()
        } finally {
            screen.cancel()
            timer.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}
