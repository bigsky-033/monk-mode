package com.bigsky033.monkmode.gymlog.data

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.addSet
import com.bigsky033.monkmode.gymlog.domain.changeLabel
import com.bigsky033.monkmode.gymlog.domain.changeNote
import com.bigsky033.monkmode.gymlog.domain.changeNoteOfEntry
import com.bigsky033.monkmode.gymlog.domain.changeNoteOfSet
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.markWarmUp
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.switchUnit
import com.bigsky033.monkmode.gymlog.domain.tick
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest

/** Workouts that are still in progress on an earlier date. */
class ForgottenWorkoutTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val clock = TestClock()
    private val workouts = WorkoutStore(database, writes, clock)

    private val monday = LocalDate.of(2027, 1, 4)
    private val sunday = monday.minusDays(1)
    private val tuesday = monday.plusDays(1)
    private val wednesday = monday.plusDays(2)
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val legCurl = newExercise("Leg Curl", ExerciseType.WeightAndReps, WeightUnit.Kg)

    @BeforeTest
    fun createExercises() = runBlocking {
        val catalog = CatalogStore(database, writes)
        listOf(legPress, legCurl).forEach { catalog.save(it).getOrThrow() }
    }

    @AfterTest
    fun close() = database.close()

    @Test
    fun `past midnight, a Workout goes on until it has not changed for 4 hours`() = runTest {
        val workout = ticked(monday)
        save(workout, monday.atTime(23, 0))

        // 3 hours, and exactly 4 hours
        listOf(tuesday.atTime(2, 0), tuesday.atTime(3, 0)).forEach {
            clock.time = it
            assertEquals(emptyList(), finishForgotten())
            assertEquals(monday, workouts.currentDate())
        }
        assertEquals(workout, saved(monday))

        // 5 hours
        clock.time = tuesday.atTime(4, 0)
        assertEquals(listOf(workout), finishForgotten())
        assertEquals(workout.finish(), saved(monday))
        assertEquals(tuesday, workouts.currentDate())
    }

    @Test
    fun `before midnight, a Workout stays in progress, whenever it was changed`() = runTest {
        save(ticked(monday), monday.atTime(10, 0))

        listOf(monday.atTime(13, 0), monday.atTime(15, 0), monday.atTime(23, 59)).forEach {
            clock.time = it
            assertEquals(emptyList(), finishForgotten())
        }
        assertEquals(ticked(monday), saved(monday))
    }

    @Test
    fun `a forgotten Workout with nothing ticked is deleted`() = runTest {
        val untouched = Workout(monday).add(legPress)
        save(untouched, monday.atTime(18, 0))
        save(Workout(tuesday), tuesday.atTime(10, 0))

        clock.time = wednesday.atTime(10, 0)

        assertEquals(listOf(untouched, Workout(tuesday)), finishForgotten())
        assertEquals(null, saved(monday))
        assertEquals(null, saved(tuesday))
    }

    @Test
    fun `one with only a note stays untouched, and the others are finished or deleted`() = runTest {
        val noted = Workout(tuesday).add(legCurl).changeNote("출장지 헬스장")
        val nothingTicked = Workout(sunday).add(legCurl)
        save(nothingTicked, sunday.atTime(18, 0))
        save(ticked(monday), monday.atTime(18, 0))
        save(noted, tuesday.atTime(10, 0))
        clock.time = wednesday.atTime(10, 0)

        val forgotten = finishForgotten()

        assertEquals(listOf(nothingTicked, ticked(monday)), forgotten)
        assertEquals(null, saved(sunday))
        assertEquals(ticked(monday).finish(), saved(monday))
        assertEquals(noted, saved(tuesday))
        // It would be Tuesday if that Workout had been saved again
        assertEquals(wednesday, workouts.currentDate())

        workouts.bringBack(forgotten).getOrThrow()
        assertEquals(noted, saved(tuesday))
        assertEquals(wednesday, workouts.currentDate())
    }

    @Test
    fun `finds a forgotten Workout only once, and nothing that is finished or from today`() =
        runTest {
            save(ticked(monday), monday.atTime(18, 0))
            save(ticked(tuesday).finish(), tuesday.atTime(18, 0))
            save(ticked(wednesday), wednesday.atTime(1, 0))

            clock.time = wednesday.atTime(18, 0)

            assertEquals(listOf(ticked(monday)), finishForgotten())
            assertEquals(emptyList(), finishForgotten())
            assertEquals(ticked(monday).finish(), saved(monday))
            assertEquals(ticked(tuesday).finish(), saved(tuesday))
            assertEquals(ticked(wednesday), saved(wednesday))
        }

    @Test
    fun `the Workout on screen is not forgotten`() = runTest {
        save(ticked(monday), monday.atTime(18, 0))
        save(ticked(tuesday), tuesday.atTime(10, 0))
        clock.time = wednesday.atTime(10, 0)

        val forgotten = workouts.finishForgotten(onScreen = monday)

        assertEquals(listOf(ticked(tuesday)), forgotten.getOrThrow())
        assertEquals(ticked(monday), saved(monday))
    }

    @Test
    fun `Undo brings all of them back as they were`() = runTest {
        val nothingTicked = Workout(tuesday).add(legCurl)
        save(ticked(monday), monday.atTime(18, 0))
        save(nothingTicked, tuesday.atTime(10, 0))
        clock.time = wednesday.atTime(10, 0)
        val forgotten = finishForgotten()

        workouts.bringBack(forgotten).getOrThrow()

        assertEquals(ticked(monday), saved(monday))
        assertEquals(nothingTicked, saved(tuesday))
    }

    @Test
    fun `after Undo, they are in progress for another 4 hours`() = runTest {
        save(ticked(monday), monday.atTime(18, 0))
        save(ticked(tuesday), tuesday.atTime(10, 0))
        clock.time = wednesday.atTime(10, 0)
        workouts.bringBack(finishForgotten()).getOrThrow()

        clock.time = wednesday.atTime(13, 0)
        assertEquals(emptyList(), finishForgotten())
        assertEquals(tuesday, workouts.currentDate())

        clock.time = wednesday.atTime(15, 0)
        assertEquals(listOf(ticked(monday), ticked(tuesday)), finishForgotten())
        assertEquals(wednesday, workouts.currentDate())
    }

    @Test
    fun `today's Workout goes on, also when yesterday's was edited after it`() = runTest {
        save(ticked(tuesday), tuesday.atTime(9, 0))
        save(ticked(monday), tuesday.atTime(10, 0))

        clock.time = tuesday.atTime(13, 0)
        assertEquals(tuesday, workouts.currentDate())

        // More than 4 hours after the last change of today, but not of Monday
        clock.time = tuesday.atTime(13, 30)
        assertEquals(monday, workouts.currentDate())
    }

    @Test
    fun `today's Workout goes on, also when Undo has brought back yesterday's`() = runTest {
        save(ticked(monday), monday.atTime(18, 0))
        save(ticked(tuesday), tuesday.atTime(10, 0))
        clock.time = tuesday.atTime(10, 30)

        workouts.bringBack(finishForgotten()).getOrThrow()

        assertEquals(ticked(monday), saved(monday))
        assertEquals(tuesday, workouts.currentDate())
    }

    @Test
    fun `an older Workout does not hold the date, and is finished 4 hours after its last change`() =
        runTest {
            save(ticked(monday), wednesday.atTime(10, 0))
            assertEquals(wednesday, workouts.currentDate())

            clock.time = wednesday.atTime(14, 0)
            assertEquals(emptyList(), finishForgotten())

            clock.time = wednesday.atTime(14, 1)
            assertEquals(listOf(ticked(monday)), finishForgotten())
            assertEquals(ticked(monday).finish(), saved(monday))
        }

    @Test
    fun `yesterday ends at midnight, however short the last change is ago`() = runTest {
        save(ticked(monday), tuesday.atTime(23, 30))

        clock.time = tuesday.atTime(23, 59)
        assertEquals(monday, workouts.currentDate())

        clock.time = wednesday.atTime(0, 0)
        assertEquals(wednesday, workouts.currentDate())
    }

    @Test
    fun `a Workout on a future date does not hold the date`() = runTest {
        save(ticked(wednesday), tuesday.atTime(10, 0))

        assertEquals(tuesday, workouts.currentDate())
    }

    @Test
    fun `Undo leaves a Workout as it is that was changed since then`() = runTest {
        val nothingTicked = Workout(tuesday).add(legCurl)
        save(ticked(monday), monday.atTime(18, 0))
        save(nothingTicked, tuesday.atTime(10, 0))
        save(ticked(wednesday), wednesday.atTime(10, 0))
        clock.time = wednesday.plusDays(1).atTime(10, 0)
        val forgotten = finishForgotten()

        // One is edited, and another one starts where one was deleted
        val edited = workouts.edit(monday) { it?.add(legPress) }.map { saved(monday) }.getOrThrow()
        workouts.edit(tuesday) { Workout(tuesday) }
        workouts.bringBack(forgotten).getOrThrow()

        assertEquals(edited, saved(monday))
        assertEquals(Workout(tuesday), saved(tuesday))
        assertEquals(ticked(wednesday), saved(wednesday))
    }

    @Test
    fun `when one of them cannot be saved, all stay as they are`() = runTest {
        save(ticked(monday), monday.atTime(18, 0))
        save(ticked(tuesday), tuesday.atTime(10, 0))
        clock.time = wednesday.atTime(10, 0)

        refuseToSave(tuesday)
        assertTrue(workouts.finishForgotten(onScreen = null).isFailure)
        assertEquals(ticked(monday), saved(monday))
        assertEquals(ticked(tuesday), saved(tuesday))

        saveAgain()
        val forgotten = finishForgotten()
        refuseToSave(tuesday)
        assertTrue(workouts.bringBack(forgotten).isFailure)
        assertEquals(ticked(monday).finish(), saved(monday))
        assertEquals(ticked(tuesday).finish(), saved(tuesday))

        saveAgain()
        workouts.bringBack(forgotten).getOrThrow()
        assertEquals(ticked(monday), saved(monday))
        assertEquals(ticked(tuesday), saved(tuesday))
    }

    @Test
    fun `a clock that was wrong finishes nothing`() = runTest {
        // A day ahead, and then right again
        save(ticked(tuesday), tuesday.atTime(18, 0))
        clock.time = monday.atTime(23, 0)
        assertEquals(emptyList(), finishForgotten())

        // The last change of an earlier Workout is in the future
        save(ticked(monday), monday.plusYears(1).atTime(18, 0))
        clock.time = wednesday.atTime(10, 0)
        assertEquals(listOf(ticked(tuesday)), finishForgotten())
        assertEquals(ticked(monday), saved(monday))
    }

    /**
     * Leg Press with a switched weight, one Set with a tick and one without, and Leg Curl without a tick. Everything has
     * a note, and Leg Press also has a label and a warm-up mark.
     */
    private fun ticked(date: LocalDate): Workout = example.copy(
        date = date,
        entries = example.entries.map { entry ->
            // Each date has its own
            entry.copy(
                id = "$date ${entry.id}",
                sets = entry.sets.map { it.copy(id = "$date ${it.id}") }
            )
        }
    )

    private val example = Workout(monday).add(legPress).add(legCurl).let {
        val entry = it.entries.first()
        val set = entry.sets.single().id
        val (weight, reps) = legPress.columns
        it.changeValue(set, weight, 10_000).changeValue(set, reps, 8)
            .switchUnit(entry.id, weight).tick(set, legPress)
            .changeLabel(set, "와이드", emptyList()).markWarmUp(set, true).addSet(entry.id)
    }.let {
        val withNotes = it.entries.fold(it.changeNote("출장지 헬스장")) { workout, entry ->
            workout.changeNoteOfEntry(entry.id, "천천히 내려가기")
        }
        it.entries.flatMap { entry -> entry.sets }.fold(withNotes) { workout, set ->
            workout.changeNoteOfSet(set.id, "벨트 없이")
        }
    }

    private suspend fun save(workout: Workout, time: LocalDateTime) {
        clock.time = time
        workouts.edit(workout.date) { workout }.getOrThrow()
    }

    private suspend fun finishForgotten() = workouts.finishForgotten(onScreen = null).getOrThrow()

    private suspend fun saved(date: LocalDate) = workouts.observe(date).first()

    private suspend fun refuseToSave(date: LocalDate) = execute(
        "CREATE TRIGGER refuse BEFORE INSERT ON workout WHEN NEW.date = '$date' " +
            "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
    )

    private suspend fun saveAgain() = execute("DROP TRIGGER refuse")

    private suspend fun execute(sql: String) = database.useWriterConnection { it.executeSQL(sql) }
}
