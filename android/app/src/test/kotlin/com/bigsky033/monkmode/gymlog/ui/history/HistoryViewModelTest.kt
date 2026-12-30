package com.bigsky033.monkmode.gymlog.ui.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.SortOrder.Ascending
import com.bigsky033.monkmode.gymlog.domain.SortOrder.Descending
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.changeType
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.rename
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Rule

class HistoryViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val monday = LocalDate.of(2027, 1, 4)
    private val pullover = newExercise("Pullover machine", ExerciseType.WeightAndReps, Lb)
    private val weight = pullover.columns.first()
    private val reps = pullover.columns.last()
    private val savedState = SavedStateHandle()
    private val screens = mutableListOf<HistoryViewModel>()
    private val viewModel by lazy { open() }

    private fun open(exerciseId: String = pullover.id) =
        HistoryViewModel(exerciseId, savedState, workouts, catalog).also { screens += it }

    @BeforeTest
    fun train() = runBlocking {
        catalog.save(pullover).getOrThrow()
        save(monday, "75 lb" to PartValues(7_500, Lb, 12), "70 lb" to PartValues(7_000, Lb, 15))
        save(monday.plusDays(7), "34 kg" to PartValues(3_400, Kg, 13))
    }

    /** Ends everything that still uses the database first. Otherwise it fails later, in another test. */
    @AfterTest
    fun close() = runBlocking {
        screens.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() }
        writes.run { }
        database.close()
    }

    @Test
    fun `opens with the newest date first`() = runTest {
        assertShows(Sorting(null, Descending), "34 kg", "75 lb", "70 lb")
    }

    @Test
    fun `sorts by a column, reverses it with the next tap, and starts again with another one`() =
        runTest {
            shown()

            viewModel.sort(weight)
            assertShows(Sorting(weight, Descending), "75 lb", "34 kg", "70 lb")
            viewModel.sort(weight)
            assertShows(Sorting(weight, Ascending), "70 lb", "34 kg", "75 lb")
            viewModel.sort(weight)
            assertShows(Sorting(weight, Descending), "75 lb", "34 kg", "70 lb")

            viewModel.sort(weight)
            viewModel.sort(reps)
            assertShows(Sorting(reps, Descending), "70 lb", "34 kg", "75 lb")

            viewModel.sort(null)
            assertShows(Sorting(null, Descending), "34 kg", "75 lb", "70 lb")
            viewModel.sort(null)
            assertShows(Sorting(null, Ascending), "75 lb", "70 lb", "34 kg")
        }

    @Test
    fun `keeps the order when Android has ended the app`() = runTest {
        shown()
        viewModel.sort(reps)
        viewModel.sort(reps)

        assertShows(Sorting(reps, Ascending), "75 lb", "34 kg", "70 lb", on = open())
    }

    @Test
    fun `a Set that is ticked meanwhile takes its place, and the name follows`() = runTest {
        shown()
        viewModel.sort(weight)

        save(monday.plusDays(8), "35 kg" to PartValues(3_500, Kg, 12))
        catalog.edit(pullover.id) { it.rename("Pullover") }.getOrThrow()

        viewModel.state.first {
            it is HistoryState.Shown && it.exercise.name == "Pullover" && it.rows.size == 4
        }
        assertShows(Sorting(weight, Descending), "35 kg", "75 lb", "34 kg", "70 lb")
    }

    @Test
    fun `an Exercise without any performed Set has no rows`() = runTest {
        val airSquat = newExercise("Air squat", ExerciseType.Reps, Kg)
        catalog.save(airSquat).getOrThrow()
        val open = WorkoutSet("open", listOf(PartValues(reps = 25)))
        val entry = WorkoutEntry("entry", airSquat.id, listOf(open))
        workouts.edit(monday.plusDays(9)) { Workout(monday.plusDays(9), listOf(entry)) }

        val state = shown(open(airSquat.id))

        assertEquals(airSquat to emptyList(), state.exercise to state.rows)
    }

    @Test
    fun `Sets from before the Exercise had a weight are last when sorted by it`() = runTest {
        val airSquat = newExercise("Air squat", ExerciseType.Reps, Kg)
        catalog.save(airSquat).getOrThrow()
        fun entry(name: String, values: PartValues) =
            listOf(WorkoutEntry(name, airSquat.id, listOf(WorkoutSet(name, listOf(values), true))))
        val tuesday = monday.plusDays(1)
        workouts.edit(tuesday) { Workout(tuesday, entry("without", PartValues(reps = 25))) }
        catalog.edit(airSquat.id) { it.changeType(ExerciseType.WeightAndReps, Kg) }.getOrThrow()
        workouts.edit(monday) { Workout(monday, entry("with", PartValues(900, Kg, 20))) }

        val screen = open(airSquat.id)
        val column = shown(screen).exercise.columns.first()
        screen.sort(column)

        assertShows(Sorting(column, Descending), "with", "without", on = screen)
    }

    @Test
    fun `notices when there is no such Exercise`() = runTest {
        assertEquals(HistoryState.Gone, open("unknown").state.first { it != HistoryState.Loading })
    }

    private suspend fun assertShows(
        sorting: Sorting,
        vararg sets: String,
        on: HistoryViewModel = viewModel
    ) {
        val state = on.state.first { it is HistoryState.Shown && it.sorting == sorting }
        assertEquals(sets.toList(), (state as HistoryState.Shown).rows.map { it.set.id })
    }

    private suspend fun shown(on: HistoryViewModel = viewModel) =
        on.state.filterIsInstance<HistoryState.Shown>().first()

    /** The names of the [sets] are their IDs. */
    private suspend fun save(date: LocalDate, vararg sets: Pair<String, PartValues>) {
        val performed = sets.map { (name, values) ->
            WorkoutSet(name, listOf(values), performed = true)
        }
        val entry = WorkoutEntry("Entry of $date", pullover.id, performed)
        workouts.edit(date) { Workout(date, listOf(entry)) }.getOrThrow()
    }
}
