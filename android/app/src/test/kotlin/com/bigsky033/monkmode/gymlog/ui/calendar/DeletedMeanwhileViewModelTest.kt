package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.viewModelScope
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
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

/** The user leaves the Calendar, deletes an Exercise that the Workout there has, and comes back. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeletedMeanwhileViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)
    private val viewModel by lazy { newCalendarViewModel(database, writes, clock) }

    private val monday = LocalDate.of(2027, 1, 4)
    private val stretching = newExercise("스트레칭", ExerciseType.Done, WeightUnit.Kg)
    private val squat = newExercise("백 스쿼트", ExerciseType.Done, WeightUnit.Kg)
    private val both = Workout(monday).add(stretching).add(squat)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `the Workout stays in progress, and another entry is open`() = onScreen(both) {
        viewModel.open(both.entries.first().id)

        deleteMeanwhile(stretching)

        // The entry is gone a moment before the other one opens
        val entry = logging { it.entries.size == 1 && it.entries.single().isOpen }.entries.single()
        assertEquals(both.entries.last(), entry.entry)
        assertEquals(both.copy(entries = both.entries.drop(1)), saved())
    }

    @Test
    fun `without any entry left, the Workout stays in progress, too`() =
        onScreen(Workout(monday).add(stretching)) {
            deleteMeanwhile(stretching)

            logging { it.entries.isEmpty() }
            assertEquals(Workout(monday), saved())
        }

    @Test
    fun `it also goes when its entry could not be saved, and the rest is saved later`() =
        onScreen(Workout(monday).add(squat)) {
            execute(
                "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
                    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
            )
            viewModel.add(stretching).join()
            viewModel.changeNote(monday, "출장지 헬스장")
            assertNotNull(writes.failure.first { it != null })

            deleteMeanwhile(stretching)

            val shown = logging { it.entries.size == 1 }
            assertEquals(squat, shown.entries.single().exercise)
            assertEquals("출장지 헬스장", shown.note)
            execute("DROP TRIGGER refuse")
            viewModel.leave()
            assertEquals(shown.entries.map { it.entry }, saved()?.entries)
            assertEquals("출장지 헬스장", saved()?.note)
        }

    @Test
    fun `its ticked Set does not count for Finish any more`() {
        val ticked = both.entries.first().let {
            it.copy(sets = it.sets.map { set -> set.copy(performed = true) })
        }
        onScreen(both.copy(entries = listOf(ticked, both.entries.last()))) {
            deleteMeanwhile(stretching)

            viewModel.finish()

            assertEquals(R.string.finish_nothing_ticked, viewModel.message.value?.text)
            assertEquals(both.entries.drop(1), saved()?.entries)
        }
    }

    @Test
    fun `a finished Workout with nothing else is gone from the screen and the calendar`() =
        onScreen(Workout(monday).add(stretching).copy(finished = true)) {
            viewModel.goTo(monday).join()

            deleteMeanwhile(stretching)

            val state = viewModel.state.first {
                it is CalendarState.NoWorkout &&
                    it.calendar.weeks.flatten().none { day -> day.hasWorkout }
            }
            assertEquals(monday, (state as CalendarState.NoWorkout).date)
            assertNull(saved())
        }

    private suspend fun deleteMeanwhile(exercise: Exercise) {
        viewModel.leave()
        viewModel.goOutOfSight()
        val use = catalog.observeUse(exercise.id).first()
        assertEquals(Result.success(true), catalog.delete(exercise.id, confirmed = use))
        viewModel.comeToFront().join()
    }

    private suspend fun logging(isExpected: (CalendarState.Logging) -> Boolean) =
        viewModel.state.first { it is CalendarState.Logging && isExpected(it) }
            as CalendarState.Logging

    private suspend fun saved(): Workout? {
        writes.run { }
        return workouts.observe(monday).first()
    }

    private suspend fun execute(sql: String) = database.useWriterConnection { it.executeSQL(sql) }

    private fun onScreen(workout: Workout, test: suspend TestScope.() -> Unit) = runTest {
        listOf(stretching, squat).forEach { catalog.save(it).getOrThrow() }
        workouts.edit(monday) { workout }.getOrThrow()
        val screen = launch { viewModel.state.collect { } }
        try {
            viewModel.comeToFront().join()
            viewModel.state.first { it is CalendarState.OfDate }
            test()
        } finally {
            screen.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}
