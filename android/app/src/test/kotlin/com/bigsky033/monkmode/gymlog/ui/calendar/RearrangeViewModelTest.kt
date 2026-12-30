package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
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
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.changeNoteOfEntry
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.removeEntry
import com.bigsky033.monkmode.gymlog.domain.untick
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import com.bigsky033.monkmode.gymlog.ui.Message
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
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** Moving, removing and swapping the entries of the Workout on screen. */
@OptIn(ExperimentalCoroutinesApi::class)
class RearrangeViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)
    private val viewModel by lazy {
        CalendarViewModel(SavedStateHandle(), workouts, catalog, clock)
    }

    private val monday = LocalDate.of(2027, 1, 4)
    private val backSquat = newExercise("Back squat", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val hipThrust = newExercise("Hip thrust", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val legExtension =
        newExercise("Leg extension", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val benchPress = newExercise("Bench press", ExerciseType.WeightAndReps, WeightUnit.Kg)

    /** With everything that a Set can have. */
    private val warmUp = WorkoutSet(
        "1",
        listOf(PartValues(4_500, WeightUnit.Kg, 12, originalWeight = 9_900)),
        performed = true,
        warmUp = true,
        label = "와이드",
        note = "벨트 없이"
    )
    private val notTicked = WorkoutSet("2", listOf(PartValues(7_500, WeightUnit.Kg, 11)))
    private val workout = Workout(
        monday,
        listOf(
            WorkoutEntry("squat", backSquat.id, listOf(notTicked.copy(id = "0"))),
            WorkoutEntry("thrust", hipThrust.id, listOf(warmUp, notTicked), "천천히 내려가기"),
            WorkoutEntry("extension", legExtension.id, listOf(notTicked.copy(id = "3")))
        ),
        note = "출장지 헬스장"
    )

    @AfterTest
    fun close() = database.close()

    @Test
    fun `every tap moves an entry by one place, also a quick one, and it stays open`() =
        onScreen(workout) {
            viewModel.open("squat")

            repeat(2) { viewModel.moveDown("squat") }
            assertEquals(listOf("thrust", "extension", "squat"), order())
            assertEquals("squat", openEntry())
            assertEquals(order(), saved()?.entries?.map { it.id })

            // One tap more than there are places
            repeat(3) { viewModel.moveUp("squat") }
            assertEquals("squat", openEntry())
            assertEquals(workout, saved())
        }

    @Test
    fun `a removed entry comes back with everything it had, and is open again`() =
        onScreen(workout) {
            viewModel.open("thrust")

            viewModel.removeEntry("thrust")
            assertEquals(listOf("squat", "extension"), order())
            assertEquals("extension", openEntry())
            assertSaid(R.string.logging_entry_removed)
            assertEquals(workout.removeEntry("thrust"), saved())

            // The second of two quick taps
            val undo = offered()
            viewModel.removeEntry("thrust")
            assertEquals("extension", openEntry())
            viewModel.undo(undo)
            assertEquals("thrust", openEntry())
            assertEquals(workout, saved())
        }

    @Test
    fun `after the last entry is removed, the new last one is open`() = onScreen(workout) {
        viewModel.open("extension")

        viewModel.removeEntry("extension")

        assertEquals("thrust", openEntry())
    }

    @Test
    fun `an entry that is not open can move or go, and the open one stays open`() =
        onScreen(workout) {
            viewModel.open("squat")

            viewModel.moveUp("extension")
            assertEquals(listOf("squat", "extension", "thrust"), order())
            viewModel.removeEntry("thrust")

            assertEquals(listOf("squat", "extension"), order())
            assertEquals("squat", openEntry())
        }

    @Test
    fun `without any entry left, the Workout stays in progress`() {
        val only = workout.copy(entries = workout.entries.take(1))
        onScreen(only) {
            viewModel.removeEntry("squat")

            assertEquals(emptyList(), order())
            assertEquals(only.copy(entries = emptyList()), saved())
            viewModel.undo(offered())
            assertEquals("squat", openEntry())
            assertEquals(only, saved())
        }
    }

    @Test
    fun `when an entry goes with its only Set, the next one opens, or else the new last one`() =
        onScreen(workout) {
            viewModel.open("squat")
            viewModel.deleteSet("0")
            assertEquals(listOf("thrust", "extension"), order())
            assertEquals("thrust", openEntry())
            viewModel.undo(offered())
            assertEquals("squat", openEntry())

            viewModel.open("extension")
            viewModel.deleteSet("3")
            assertEquals(listOf("squat", "thrust"), order())
            assertEquals("thrust", openEntry())
            viewModel.undo(offered())
            assertEquals("extension", openEntry())
            assertEquals(workout, saved())
        }

    @Test
    fun `without ticked Sets, a swap replaces the entry and opens the new one`() {
        val nothingTicked = workout.untick("1")
        onScreen(nothingTicked) {
            viewModel.open("thrust")

            viewModel.swap("thrust", benchPress)
            val names = logging().entries.map { it.exercise.name }
            assertEquals(listOf("Back squat", "Bench press", "Leg extension"), names)
            assertEquals(logging().entries[1].entry.id, openEntry())
            assertSaid(R.string.logging_entry_swapped)
            assertEquals(logging().entries.map { it.entry }, saved()?.entries)

            viewModel.undo(offered())
            assertEquals("thrust", openEntry())
            assertEquals(nothingTicked, saved())
        }
    }

    @Test
    fun `with ticked Sets, a swap keeps them with the note, and opens the new entry below`() =
        onScreen(workout) {
            viewModel.open("thrust")

            viewModel.swap("thrust", benchPress)
            val entries = logging().entries.map { it.entry }
            assertEquals(4, entries.size)
            assertEquals(workout.entries[1].copy(sets = listOf(warmUp)), entries[1])
            assertEquals(benchPress.id, entries[2].exerciseId)
            assertEquals(entries[2].id, openEntry())
            assertEquals(entries, saved()?.entries)

            viewModel.undo(offered())
            assertEquals("thrust", openEntry())
            assertEquals(workout, saved())
        }

    @Test
    fun `a swap for the same Exercise changes nothing, and offers no Undo`() = onScreen(workout) {
        viewModel.open("thrust")

        viewModel.swap("thrust", hipThrust)

        assertNull(viewModel.message.value)
        assertEquals("thrust", openEntry())
        assertEquals(workout, saved())
    }

    @Test
    fun `an Exercise that only Undo knows of cannot be deleted`() = onScreen(workout) {
        val changes = listOf<() -> Unit>(
            { viewModel.removeEntry("squat") },
            { viewModel.swap("squat", benchPress) }
        )
        changes.forEach { change ->
            change()
            saved()

            assertEquals(Result.success(false), catalog.delete(backSquat.id))
            viewModel.undo(offered())
            assertEquals(workout, saved())
        }
    }

    @Test
    fun `a note counts until its entry is gone, and does not end Undo after that`() =
        onScreen(workout) {
            viewModel.changeNoteOfEntry("squat", "벤치 낮은 쪽")
            viewModel.swap("squat", benchPress)
            val undo = offered()

            // The keyboard can still send the last word when the menu is closing
            viewModel.changeNoteOfEntry("squat", "벤치 낮은 쪽")

            assertEquals(listOf("", "천천히 내려가기", ""), saved()?.entries?.map { it.note })
            viewModel.undo(undo)
            assertEquals(workout.changeNoteOfEntry("squat", "벤치 낮은 쪽"), saved())
        }

    @Test
    fun `what could not be saved can be undone, and an Undo that failed is saved later`() =
        onScreen(workout) {
            val changes = listOf<() -> Unit>(
                { viewModel.removeEntry("thrust") },
                { viewModel.swap("thrust", benchPress) }
            )
            changes.forEach { change ->
                refuse()
                change()
                assertEquals(workout, saved())
                viewModel.undo(offered())
                assertEquals(workout.entries, logging().entries.map { it.entry })
                acceptAgain()
                assertEquals(workout, saved())

                change()
                val changed = saved()
                refuse()
                viewModel.undo(offered())
                assertEquals(changed, saved())
                assertEquals(workout.entries, logging().entries.map { it.entry })
                // Only the Workout on screen has it now
                assertEquals(Result.success(false), catalog.delete(hipThrust.id))
                acceptAgain()
                viewModel.open("squat")
                assertEquals(workout, saved())
            }
        }

    @Test
    fun `a move that could not be saved is also saved by a swap that changes nothing`() =
        onScreen(workout) {
            refuse()
            viewModel.moveDown("squat")
            assertEquals(workout, saved())

            acceptAgain()
            viewModel.swap("squat", backSquat)
            assertEquals(listOf("thrust", "squat", "extension"), saved()?.entries?.map { it.id })
        }

    @Test
    fun `a move that could not be saved is saved with the next one`() = onScreen(workout) {
        refuse()
        viewModel.moveDown("squat")
        assertEquals(workout, saved())
        assertEquals(listOf("thrust", "squat", "extension"), order())

        acceptAgain()
        viewModel.moveDown("squat")
        assertEquals(listOf("thrust", "extension", "squat"), saved()?.entries?.map { it.id })
    }

    private fun assertSaid(@StringRes text: Int) = assertEquals(text, offered().text)

    private fun offered(): Message = assertNotNull(viewModel.message.value)

    private suspend fun refuse() = execute(
        "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
            "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
    )

    private suspend fun acceptAgain() = execute("DROP TRIGGER refuse")

    private suspend fun execute(sql: String) {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    private suspend fun saved(): Workout? {
        writes.run { }
        return workouts.observe(monday).first()
    }

    private fun TestScope.logging(): CalendarState.Logging {
        runCurrent()
        return viewModel.state.value as CalendarState.Logging
    }

    private fun TestScope.order() = logging().entries.map { it.entry.id }

    private fun TestScope.openEntry() = logging().entries.single { it.isOpen }.entry.id

    /** Runs [test] with [workout] on screen, and ends everything that still uses the database. */
    private fun onScreen(workout: Workout, test: suspend TestScope.() -> Unit) = runTest {
        listOf(backSquat, hipThrust, legExtension, benchPress).forEach {
            catalog.save(it).getOrThrow()
        }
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
