package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.viewModelScope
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
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** Nothing that the user does with a Workout ever changes a Routine. */
@OptIn(ExperimentalCoroutinesApi::class)
class RoutineStaysTest {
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
    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val hipThrust = newExercise("힙 쓰러스트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val squatDay = Routine(
        id = "A",
        name = "스쿼트 데이",
        entries = listOf(
            RoutineEntry("a", squat.id, 4, "5", "벨트 없이"),
            RoutineEntry("b", hipThrust.id, 4, "8–12"),
            RoutineEntry("c", squat.id)
        )
    )
    private val choice = RoutineChoice(squatDay, listOf(squat, hipThrust))
    private val weight = squat.columns.first()
    private val reps = squat.columns.last()

    private var workout: Workout? = null
    private val entry: WorkoutEntry get() = checkNotNull(workout).entries.first()
    private val set get() = entry.sets.first()

    /** One after the other. Each one changes the Workout of before. */
    private val changes = listOf<Pair<String, suspend () -> Unit>>(
        "add an Exercise" to { viewModel.add(hipThrust).join() },
        "add a Routine" to { viewModel.add(choice).join() },
        "type a weight" to { viewModel.changeValue(set.id, weight, "62.5") },
        "type the reps" to { viewModel.changeValue(set.id, reps, "5") },
        "tick" to { viewModel.tick(set.id, squat) },
        "untick" to { viewModel.untick(set.id) },
        "switch the unit" to { viewModel.switchUnit(entry.id, weight) },
        "add a Set" to { viewModel.addSet(entry.id) },
        "mark a Warm-up Set" to { viewModel.markWarmUp(set.id, true) },
        "label a Set" to { viewModel.changeLabel(set.id, "와이드", emptyList()) },
        "write about a Set" to { viewModel.changeNoteOfSet(set.id, "안장 4칸") },
        "delete a Set" to { viewModel.deleteSet(set.id) },
        "write about an entry" to { viewModel.changeNoteOfEntry(entry.id, "안장 4칸") },
        "write about the day" to { viewModel.changeNote(monday, "출장지 헬스장") },
        "move down" to { viewModel.moveDown(entry.id) },
        "move up" to { viewModel.moveUp(checkNotNull(workout).entries.last().id) },
        "swap" to { viewModel.swap(entry.id, squat).join() },
        "remove" to { viewModel.removeEntry(entry.id) },
        "undo" to { viewModel.undo(checkNotNull(viewModel.message.value)) },
        "type again" to { viewModel.changeValue(set.id, reps, "8") },
        "tick again" to { viewModel.tick(set.id, squat) },
        "finish" to { viewModel.finish() },
        "edit" to { viewModel.edit() },
        "delete the Workout" to { viewModel.delete(monday) }
    )

    @AfterTest
    fun close() = database.close()

    @Test
    fun `every kind of change leaves the Routine as it was`() = runTest {
        listOf(squat, hipThrust).forEach { catalog.save(it).getOrThrow() }
        routines.add(squatDay).getOrThrow()
        val before = rowsOfRoutines()
        clock.time = monday.atTime(18, 0)
        val screen = launch { viewModel.state.collect { } }
        try {
            viewModel.comeToFront().join()
            viewModel.state.first { it is CalendarState.NoWorkout }
            viewModel.start(choice)
            viewModel.state.first { it is CalendarState.Logging }
            workout = assertNotNull(saved())
            assertEquals(before, rowsOfRoutines())

            changes.forEach { (name, change) ->
                change()

                val after = saved()
                assertNotEquals(workout, after, name)
                workout = after
                assertEquals(before, rowsOfRoutines(), name)
                assertEquals(listOf(squatDay), routines.observeAll().first(), name)
            }
        } finally {
            screen.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }

    private suspend fun saved(): Workout? {
        writes.run { }
        return workouts.observe(monday).first()
    }

    private suspend fun rowsOfRoutines() = database.tables().filterKeys { it.startsWith("routine") }
        .also { tables -> assertEquals(setOf("routine", "routine_entry"), tables.keys) }
}
