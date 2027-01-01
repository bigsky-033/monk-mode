package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.RefusingDriver
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** Every new entry in the Workout on screen starts with the numbers of last time. */
@OptIn(ExperimentalCoroutinesApi::class)
class FillInViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val queries = SlowQueries()
    private val driver = RefusingDriver()
    private val database = inMemoryDatabase(queries, driver)
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)
    private val routines = RoutineStore(database, writes)
    private val viewModel by lazy { newCalendarViewModel(database, writes, clock) }

    private val monday = LocalDate.of(2027, 1, 4)
    private val pullover = newExercise("풀오버 머신", ExerciseType.WeightAndReps, Lb)
    private val shrug = newExercise("덤벨 슈러그", ExerciseType.WeightAndReps, Kg)
    private val deadliftDay = Routine(
        id = "D",
        name = "데드리프트 데이",
        entries = listOf(
            RoutineEntry("a", pullover.id, 4, "12–15"),
            RoutineEntry("b", shrug.id, 3, "15")
        )
    )
    private val choice = RoutineChoice(deadliftDay, listOf(pullover, shrug))

    private val usual = listOf(15, 14, 13).map { PartValues(7_500, Lb, it) }
    private val elsewhere = listOf(PartValues(3_200, Kg, 15), PartValues(3_200, Kg, 14))
    private val shrugs = listOf(PartValues(2_200, Kg, 15))
    private val noShrugs = List(3) { PartValues(unit = Kg) }

    /** Each of them has everything that a Set can have. */
    private val twoWeeksAgo = trained(monday.minusDays(14), pullover to usual, shrug to shrugs)

    /** At another gym. */
    private val lastWeek = trained(monday.minusDays(7), pullover to elsewhere)

    /** Everything that was on screen. */
    private val seen = mutableListOf<CalendarState>()

    @AfterTest
    fun close() = database.close()

    @Test
    fun `the next Workout from the same Routine only needs the ticks`() = onMonday {
        workouts.edit(monday.minusDays(7)) { null }.getOrThrow()

        viewModel.start(choice)

        val entries = entries { it.isNotEmpty() }
        assertEquals(listOf(usual, shrugs), entries.map { it.values() })
        val sets = entries.first().sets
        assertEquals(List(3) { "와이드" to true }, sets.map { it.label to it.warmUp })
        assertEquals(List(3) { "" to false }, sets.map { it.note to it.performed })
        assertEquals("", entries.first().note)
        sets.forEach { assertTrue(viewModel.tick(it.id, pullover)) }
        viewModel.finish()
        val saved = assertNotNull(saved())
        assertEquals(sets.map { it.copy(performed = true) }, saved.entries.single().sets)
    }

    @Test
    fun `after one Workout at another gym, everything is as usual again`() = onMonday {
        viewModel.start(choice)
        assertEquals(listOf(usual, shrugs), entries { it.isNotEmpty() }.map { it.values() })

        viewModel.add(pullover).join()
        assertEquals(usual, entries { it.size == 3 }.last().values())
        assertEquals(entries { true }, saved()?.entries)
    }

    @Test
    fun `an Exercise that was only ever done in another unit is filled in, too`() = onMonday {
        workouts.edit(monday.minusDays(14)) { null }.getOrThrow()

        viewModel.start(choice)

        assertEquals(listOf(elsewhere, noShrugs), entries { it.isNotEmpty() }.map { it.values() })
    }

    @Test
    fun `a swapped entry starts with the numbers of its new Exercise, and Undo works`() = onMonday {
        viewModel.start(choice)
        val before = entries { it.isNotEmpty() }

        viewModel.swap(before.first().id, shrug).join()

        assertEquals(listOf(shrugs, shrugs), entries { it != before }.map { it.values() })
        viewModel.undo(assertNotNull(viewModel.message.value))
        assertEquals(before, entries { it == before })
        assertEquals(before, saved()?.entries)
    }

    @Test
    fun `another Routine is filled in, and Undo takes only that one away`() = onMonday {
        viewModel.startEmpty()
        viewModel.state.first { it is CalendarState.Logging }

        viewModel.add(choice).join()

        assertEquals(listOf(usual, shrugs), entries { it.isNotEmpty() }.map { it.values() })
        viewModel.undo(assertNotNull(viewModel.message.value))
        assertEquals(Workout(monday), saved())
    }

    @Test
    fun `on a past date, only what was before it counts`() = onMonday {
        workouts.edit(monday) { trained(monday, shrug to shrugs) }.getOrThrow()
        viewModel.goTo(monday.minusDays(8)).join()

        viewModel.start(choice)
        assertEquals(listOf(usual, shrugs), entries { it.isNotEmpty() }.map { it.values() })

        viewModel.goTo(monday.minusDays(15)).join()
        viewModel.state.first { it is CalendarState.NoWorkout }
        viewModel.start(choice)
        val empty = List(4) { PartValues(unit = Lb) }
        val first = viewModel.state.first {
            it is CalendarState.Logging && it.date == monday.minusDays(15)
        } as CalendarState.Logging
        assertEquals(listOf(empty, noShrugs), first.entries.map { it.entry.values() })
    }

    @Test
    fun `an entry that is added to a past date or swapped there has what was before it`() =
        onMonday {
            // With other numbers than before the past date
            val later = trained(
                monday.minusDays(1),
                pullover to usual.take(1),
                shrug to shrugs + shrugs
            )
            workouts.edit(later.date) { later }.getOrThrow()
            viewModel.goTo(monday.minusDays(8)).join()
            viewModel.startEmpty()
            viewModel.state.first { it is CalendarState.Logging }

            viewModel.add(pullover).join()
            val added = entries { it.isNotEmpty() }.single()
            assertEquals(usual, added.values())

            viewModel.swap(added.id, shrug).join()
            val swapped = entries { it.single().id != added.id }.single()
            assertEquals(shrugs, swapped.values())
            assertEquals(listOf(swapped), saved(monday.minusDays(8))?.entries)
        }

    @Test
    fun `a new Routine from the Workout only has what was ticked`() = onMonday {
        viewModel.start(choice)
        val sets = entries { it.size == 2 }.first().sets
        sets.forEach { viewModel.markWarmUp(it.id, false) }
        sets.take(2).forEach { assertTrue(viewModel.tick(it.id, pullover)) }
        viewModel.finish()

        viewModel.newRoutine.start("1월 4일")
        viewModel.saveAsRoutine(monday)

        val new = routines.observeAll().first { it.size == 2 }.last()
        assertEquals(listOf(pullover.id to 2), new.entries.map { it.exerciseId to it.targetSets })
    }

    @Test
    fun `when last time cannot be read, every entry comes with empty Sets, and can be logged`() =
        onMonday {
            // The only query that numbers its rows is the one for last time
            driver.refuses = { sql, _ -> "ROW_NUMBER" in sql }
            val noPullovers = List(4) { PartValues(unit = Lb) }
            val noShrug = List(1) { PartValues(unit = Kg) }

            viewModel.start(choice)
            val started = entries { it.size == 2 }
            viewModel.add(shrug).join()
            viewModel.swap(started.last().id, pullover).join()
            viewModel.add(choice).join()

            val all = entries { it.size == 5 }
            assertEquals(
                listOf(noPullovers, noPullovers.take(3), noShrug, noPullovers, noShrugs),
                all.map { it.values() }
            )
            val set = all[2].sets.single().id
            viewModel.changeValue(set, shrug.columns.last(), "15")
            assertTrue(viewModel.tick(set, shrug))
            val logged = entries { it[2].sets.single().performed }
            assertEquals(logged, saved()?.entries)
            assertNull(writes.failure.value)
        }

    @Test
    fun `an entry is never on screen without its numbers`() = onMonday {
        viewModel.start(choice)
        entries { it.size == 2 }
        whileSlow({ viewModel.add(pullover) }) {
            assertEquals(2, entries { true }.size)
        }
        entries { it.size == 3 }
        whileSlow({ viewModel.add(choice) }) {}
        entries { it.size == 5 }

        val sets = seen.filterIsInstance<CalendarState.Logging>()
            .flatMap { it.entries }.flatMap { it.entry.sets }
        assertEquals(emptyList(), sets.filter { set -> set.values.any { it.reps == null } })
    }

    @Test
    fun `what the user does while the database is slow stays, and the entry comes on top of it`() =
        onMonday {
            viewModel.start(choice)
            val set = entries { it.isNotEmpty() }.first().sets.first().id

            whileSlow({ viewModel.add(pullover) }) { viewModel.tick(set, pullover) }

            val entries = entries { it.size == 3 }
            assertEquals(listOf(true, false, false), entries.first().sets.map { it.performed })
            assertEquals(usual, entries.last().values())
            assertEquals(entries, saved()?.entries)
        }

    @Test
    fun `a Workout that was finished or deleted meanwhile stays like that`() = onMonday {
        viewModel.start(choice)
        val entry = entries { it.isNotEmpty() }.first()
        viewModel.tick(entry.sets.first().id, pullover)
        val taps = listOf(
            { viewModel.add(pullover) },
            { viewModel.add(choice) },
            { viewModel.swap(entry.id, shrug) }
        )

        taps.forEach { tap ->
            whileSlow(tap) { viewModel.finish() }
            assertEquals(1, saved()?.entries?.single()?.sets?.size)
            assertEquals(true, saved()?.finished)
            viewModel.edit()
        }
        taps.forEach { tap ->
            whileSlow(tap) { viewModel.delete(monday) }
            assertEquals(null, saved())
            viewModel.undo(assertNotNull(viewModel.message.value))
        }
    }

    @Test
    fun `an entry never comes into the Workout of another date`() = onMonday {
        val other = saved(lastWeek.date)
        viewModel.start(choice)
        val entry = entries { it.isNotEmpty() }.first()
        val before = saved()

        listOf(
            { viewModel.add(shrug) },
            { viewModel.add(choice) },
            { viewModel.swap(entry.id, shrug) }
        ).forEach { tap ->
            whileSlow(tap) {
                viewModel.goTo(lastWeek.date).join()
                viewModel.state.first { it is CalendarState.Reading }
            }

            assertEquals(other, saved(lastWeek.date))
            assertEquals(before, saved())
            assertNull(writes.failure.value)
            viewModel.goTo(monday).join()
        }
    }

    /** The user does [meanwhile] after the [tap], before the database has answered to that. */
    private suspend fun TestScope.whileSlow(tap: () -> Job, meanwhile: suspend () -> Unit) {
        val filling = queries.hold {
            tap().also { runCurrent() }
        }
        assertTrue(filling.isActive)
        meanwhile()
        assertTrue(filling.isActive)
        queries.goOn()
        filling.join()
    }

    private fun WorkoutEntry.values() = sets.map { it.values.single() }

    private suspend fun entries(isReady: (List<WorkoutEntry>) -> Boolean): List<WorkoutEntry> {
        val state = viewModel.state.first { state ->
            state is CalendarState.Logging && isReady(state.entries.map { it.entry })
        }
        return (state as CalendarState.Logging).entries.map { it.entry }
    }

    private suspend fun saved(date: LocalDate = monday): Workout? {
        writes.run { }
        return workouts.observe(date).first()
    }

    /** A finished Workout from the Routine. */
    private fun trained(date: LocalDate, vararg done: Pair<Exercise, List<PartValues>>) = Workout(
        date,
        done.map { (exercise, values) ->
            val id = "$date ${exercise.name}"
            val sets = values.mapIndexed { place, it ->
                WorkoutSet("$id $place", listOf(it), true, warmUp = true, "와이드", "벨트 없이")
            }
            WorkoutEntry(id, exercise.id, sets, "출장지 헬스장", deadliftDay.id)
        },
        finished = true
    )

    /** Runs [test] with no Workout on screen, and ends everything that still uses the database. */
    private fun onMonday(test: suspend TestScope.() -> Unit) = runTest {
        listOf(pullover, shrug).forEach { catalog.save(it).getOrThrow() }
        routines.add(deadliftDay).getOrThrow()
        listOf(twoWeeksAgo, lastWeek).forEach { workouts.edit(it.date) { _ -> it }.getOrThrow() }
        clock.time = monday.atTime(18, 0)
        val screen = launch { viewModel.state.collect { seen += it } }
        try {
            viewModel.comeToFront().join()
            viewModel.state.first { it is CalendarState.NoWorkout }
            test()
        } finally {
            queries.goOn()
            screen.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}

/**
 * Keeps what the test asks the database during [hold] until [goOn]. Everything else has its answer as soon as ever.
 *
 * Only one thread, the one of the test, ever holds something or lets it go on. So no query can be forgotten in between. The
 * other threads have queries that are running already. Holding one of those would hold up all others.
 */
private class SlowQueries : CoroutineDispatcher() {
    private val testThread = Thread.currentThread()
    private val waiting = mutableListOf<Runnable>()
    private var isHolding = false

    fun <T> hold(ask: () -> T): T {
        isHolding = true
        return try {
            ask()
        } finally {
            isHolding = false
        }
    }

    fun goOn() {
        waiting.forEach { Dispatchers.IO.dispatch(EmptyCoroutineContext, it) }
        waiting.clear()
    }

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        if (Thread.currentThread() == testThread && isHolding) {
            waiting += block
        } else {
            Dispatchers.IO.dispatch(context, block)
        }
    }
}
