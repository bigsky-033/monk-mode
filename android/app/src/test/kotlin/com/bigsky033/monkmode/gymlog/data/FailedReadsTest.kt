package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeLabel
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A database that cannot answer for a moment. */
@RunWith(RobolectricTestRunner::class)
class FailedReadsTest {
    private val driver = RefusingDriver()
    private val database = inMemoryDatabase(driver = driver)
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val catalog = CatalogStore(database, writes)
    private val routines = RoutineStore(database, writes)

    private val squat = newExercise("Back squat", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val routine = newRoutine("Squat day").add(squat)
    private val workout = Workout(LocalDate.of(2027, 1, 4)).add(squat).let {
        it.changeLabel(it.entries.single().sets.single().id, "Paused", emptyList())
    }

    /** Everything that a screen can follow. */
    private val all: Map<String, Flow<Any?>> = mapOf(
        "Workout" to workouts.observe(workout.date),
        "dates" to workouts.observeDates(),
        "recent Exercises" to workouts.observeRecentExerciseIds(),
        "Set Labels" to workouts.observeLabels(squat.id, exceptDate = workout.date.plusDays(1)),
        "history" to workouts.observeHistory(squat.id),
        "Exercises" to catalog.observeAll(),
        "whether it is in a Workout" to catalog.observeIsInWorkout(squat.id),
        "whether it is in a Routine" to catalog.observeIsInRoutine(squat.id),
        "what goes with the Exercise" to catalog.observeUse(squat.id),
        "Routines" to routines.observeAll(),
        "Routine" to routines.observe(routine.id)
    )

    @AfterTest
    fun close() = database.close()

    @Test
    fun `whoever follows something hears of it as soon as it can be read`() = runTest {
        catalog.save(squat).getOrThrow()
        workouts.edit(workout.date) { workout }.getOrThrow()
        routines.add(routine).getOrThrow()

        all.forEach { (name, flow) ->
            val answer = flow.first()
            val left = AtomicInteger(3)
            // Not the query with which Room finds out what has changed
            driver.refuses = { sql, _ ->
                sql.startsWith("SELECT") && "room_" !in sql && left.getAndDecrement() > 0
            }

            assertEquals(answer, flow.first(), name)
            assertTrue(left.get() <= 0, name)
        }
    }

    @Test
    fun `only a failed read is tried again`() = runTest {
        var asked = 0
        listOf(CancellationException("Ended by the test"), OutOfMemoryError()).forEach { end ->
            val failing = flow<Int> {
                asked++
                throw end
            }
            assertEquals(end, assertFailsWith<Throwable> { failing.untilItCanBeRead().first() })
        }
        assertEquals(2, asked)
    }

    @Test
    fun `a read that fails is not one that finds nothing, and ends with whoever has asked`() =
        runTest {
            assertEquals(1, readOrNull { 1 })
            assertNull(readOrNull<Int> { error("Refused by the test") })
            assertFailsWith<CancellationException> {
                readOrNull<Int> { throw CancellationException("Ended by the test") }
            }
        }
}
