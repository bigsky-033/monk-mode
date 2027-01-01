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
import com.bigsky033.monkmode.gymlog.data.hold
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.data.tables
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.reopen
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import com.bigsky033.monkmode.gymlog.ui.routines.RoutineNameState
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule

@OptIn(ExperimentalCoroutinesApi::class)
class SaveAsRoutineViewModelTest {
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
    private val stretching = newExercise("스트레칭", ExerciseType.Done, WeightUnit.Kg)
    private val hipThrust = newExercise("힙 쓰러스트", ExerciseType.Done, WeightUnit.Kg)
        .copy(hidden = true)
    private val squatDay = Routine(
        id = "A",
        name = "스쿼트 데이",
        entries = listOf(
            RoutineEntry("a", stretching.id, 3),
            RoutineEntry("b", hipThrust.id, 4, "8–12", "벨트 없이")
        )
    )

    /** From this Routine, but with one Set of each Exercise less than the Target says. */
    private val workout = Workout(
        date = monday,
        entries = squatDay.entries.map { entry ->
            WorkoutEntry(
                id = "${entry.id} of monday",
                exerciseId = entry.exerciseId,
                sets = List(checkNotNull(entry.targetSets) - 1) {
                    WorkoutSet("${entry.id} $it", listOf(PartValues()), performed = true)
                },
                routineId = squatDay.id,
                targetSets = entry.targetSets,
                targetReps = entry.targetReps,
                routineNote = entry.note
            )
        },
        finished = true
    )

    @AfterTest
    fun close() = database.close()

    @Test
    fun `the new Routine is the last one, and nothing else changes`() = onScreen {
        val before = tables()
        val old = before.getValue("routine").single()
        val oldEntries = before.getValue("routine_entry")

        viewModel.newRoutine.start("1월 4일")
        viewModel.saveAsRoutine(monday)
        val id = viewModel.newRoutine.state.first { it?.savedAs != null }?.savedAs

        val (first, new) = routines.observeAll().first()
        assertEquals(squatDay, first)
        assertEquals(id, new.id)
        assertEquals("1월 4일", new.name)
        assertEquals(listOf(stretching.id, hipThrust.id), new.entries.map { it.exerciseId })
        assertEquals(listOf(2, 3), new.entries.map { it.targetSets })
        val after = tables()
        assertEquals(old, after.getValue("routine").first())
        assertEquals(oldEntries, after.getValue("routine_entry").take(oldEntries.size))
        // With the link to the Routine that the Workout came from
        assertEquals(before - ROUTINE_TABLES, after - ROUTINE_TABLES)
        assertEquals(listOf("A", "A"), saved()?.entries?.map { it.routineId })
    }

    @Test
    fun `the second of two quick taps saves nothing more, and neither does one after that`() =
        onScreen {
            viewModel.newRoutine.start("1월 4일")

            repeat(2) { viewModel.saveAsRoutine(monday) }
            viewModel.newRoutine.state.first { it?.savedAs != null }
            viewModel.saveAsRoutine(monday)

            assertEquals(listOf("스쿼트 데이", "1월 4일"), names())
        }

    @Test
    fun `a name that could not be saved stays, and can be saved later`() = onScreen {
        execute(
            "CREATE TRIGGER refuse BEFORE INSERT ON routine_entry " +
                "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
        )
        viewModel.newRoutine.start("1월 4일")
        viewModel.saveAsRoutine(monday)
        assertEquals(RoutineNameState("1월 4일"), viewModel.newRoutine.state.first { !it!!.isSaving })
        assertNotNull(writes.failure.value)
        assertEquals(listOf("스쿼트 데이"), names())

        execute("DROP TRIGGER refuse")
        viewModel.saveAsRoutine(monday)
        viewModel.newRoutine.state.first { it?.savedAs != null }

        assertEquals(listOf("스쿼트 데이", "1월 4일"), names())
    }

    @Test
    fun `a slow save gets the name that is on screen, and only once`() = onScreen {
        viewModel.newRoutine.start("1월 4일")
        val slowDatabase = hold(writes)
        viewModel.saveAsRoutine(monday)

        viewModel.newRoutine.change("벤치 데이")
        viewModel.saveAsRoutine(monday)
        slowDatabase.complete(Unit)
        val saved = viewModel.newRoutine.state.first { it?.savedAs != null }
        // While the sheet moves out
        viewModel.newRoutine.change("맨몸 데이")
        viewModel.saveAsRoutine(monday)

        assertEquals(saved, viewModel.newRoutine.state.value)
        assertEquals(listOf("스쿼트 데이", saved?.text), names())
    }

    @Test
    fun `closing during a slow save waits for the answer`() = onScreen {
        viewModel.newRoutine.start("1월 4일")
        val slowDatabase = hold(writes)
        viewModel.saveAsRoutine(monday)

        viewModel.newRoutine.close()
        val closed = viewModel.newRoutine.state.value
        slowDatabase.complete(Unit)

        assertEquals("1월 4일", closed?.text)
        viewModel.newRoutine.state.first { it?.savedAs != null }
        assertEquals(listOf("스쿼트 데이", "1월 4일"), names())
    }

    @Test
    fun `spaces alone are no name`() = onScreen {
        viewModel.newRoutine.start(" ")

        viewModel.saveAsRoutine(monday)

        assertEquals(listOf("스쿼트 데이"), names())
    }

    @Test
    fun `nothing is saved for another date, or for a Workout in progress`() = onScreen {
        viewModel.newRoutine.start("1월 4일")
        viewModel.saveAsRoutine(monday.minusDays(1))
        viewModel.edit()
        viewModel.saveAsRoutine(monday)

        assertEquals(listOf("스쿼트 데이"), names())
        assertEquals(workout.reopen(), saved())
    }

    /** As everything that the user does there. */
    @Test
    fun `it also saves a Workout that could not be saved before`() = onScreen {
        viewModel.edit()
        execute(
            "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
                "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
        )
        viewModel.finish()
        writes.failure.first { it != null }
        execute("DROP TRIGGER refuse")
        assertEquals(workout.reopen(), saved())

        viewModel.newRoutine.start("1월 4일")
        viewModel.saveAsRoutine(monday)

        assertEquals(workout, saved())
    }

    @Test
    fun `the message about it takes the place of the one about Finish`() = onScreen {
        viewModel.edit()
        viewModel.finish()
        assertNotNull(viewModel.message.value?.undo)

        viewModel.tellOfNewRoutine()

        assertEquals(R.string.workout_saved_as_routine, viewModel.message.value?.text)
        assertNull(viewModel.message.value?.undo)
    }

    private suspend fun names(): List<String> {
        writes.run { }
        return routines.observeAll().first().map { it.name }
    }

    private suspend fun saved(): Workout? {
        writes.run { }
        return workouts.observe(monday).first()
    }

    private suspend fun tables(): Map<String, List<Map<String, String?>>> {
        writes.run { }
        return database.tables()
    }

    private suspend fun execute(sql: String) {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    /** Runs [test] with the finished [workout] on screen, and ends everything that still uses the database. */
    private fun onScreen(test: suspend TestScope.() -> Unit) = runTest {
        listOf(stretching, hipThrust).forEach { catalog.save(it).getOrThrow() }
        routines.add(squatDay).getOrThrow()
        workouts.edit(monday) { workout }.getOrThrow()
        clock.time = monday.atTime(18, 0)
        val screen = launch { viewModel.state.collect { } }
        try {
            viewModel.comeToFront().join()
            viewModel.state.first { it is CalendarState.Reading }
            test()
        } finally {
            screen.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}

private val ROUTINE_TABLES = setOf("routine", "routine_entry")
