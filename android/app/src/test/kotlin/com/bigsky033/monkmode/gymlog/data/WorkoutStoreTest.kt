package com.bigsky033.monkmode.gymlog.data

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteException
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.addSet
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.reopen
import com.bigsky033.monkmode.gymlog.domain.tick
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest

class WorkoutStoreTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val clock = TestClock()
    private val workouts = WorkoutStore(database, writes, clock)

    private val monday = LocalDate.of(2027, 1, 4)
    private val tuesday = monday.plusDays(1)
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val legCurl = newExercise("Leg Curl", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val plank = newExercise("Plank", ExerciseType.Time, WeightUnit.Kg)
    private val elliptical = newExercise("일립티컬", ExerciseType.Cardio, WeightUnit.Kg)

    @BeforeTest
    fun createExercises() = runBlocking {
        val catalog = CatalogStore(database, writes)
        listOf(legPress, legCurl, plank, elliptical).forEach { catalog.save(it).getOrThrow() }
    }

    @AfterTest
    fun close() = database.close()

    @Test
    fun `reads back what was saved, in the same order`() = runTest {
        val sets = (12 downTo 1).map {
            WorkoutSet("$it", listOf(PartValues(it * 250, WeightUnit.Lb, it)), performed = it > 6)
        }
        val empty = listOf(PartValues(unit = WeightUnit.Kg))
        val workout = Workout(
            monday,
            listOf(
                WorkoutEntry("b", legPress.id, sets),
                WorkoutEntry("c", legCurl.id, listOf(WorkoutSet("0", empty))),
                WorkoutEntry("a", legPress.id, listOf(WorkoutSet("99", empty)))
            )
        )

        workouts.edit(monday) { workout }

        assertEquals(workout, workouts.observe(monday).first())
        assertNull(workouts.observe(tuesday).first())
    }

    @Test
    fun `keeps every value apart, and an empty one empty`() = runTest {
        fun entry(id: String, exercise: Exercise, vararg values: PartValues): WorkoutEntry {
            val sets = values.mapIndexed { index, it -> WorkoutSet("$id$index", listOf(it)) }
            return WorkoutEntry(id, exercise.id, sets)
        }
        val entries = listOf(
            entry(
                "a",
                legCurl,
                PartValues(4_500, WeightUnit.Kg, reps = 8, originalWeight = 10_000),
                PartValues(unit = WeightUnit.Kg, reps = 0)
            ),
            entry(
                "b",
                elliptical,
                PartValues(seconds = 720, speed = 850, incline = 400),
                PartValues(seconds = 0, speed = null, incline = 0),
                PartValues()
            )
        )

        workouts.edit(monday) { Workout(monday, entries) }

        assertEquals(entries, workouts.observe(monday).first()?.entries)
    }

    @Test
    fun `keeps warm-up marks, Set Labels and every note apart`() = runTest {
        val values = listOf(PartValues(2_500, WeightUnit.Kg, 8))
        val sets = listOf(
            WorkoutSet("1", values, warmUp = true),
            WorkoutSet("2", values, performed = true, label = "와이드"),
            WorkoutSet("3", values, note = "벨트 없이\n천천히 내려가기")
        )
        val entries = listOf(
            WorkoutEntry("a", legCurl.id, sets, note = "벤치 낮은 쪽"),
            WorkoutEntry("b", legCurl.id, listOf(WorkoutSet("4", values)))
        )
        val workout = Workout(monday, entries, note = "출장지 헬스장")

        workouts.edit(monday) { workout }

        assertEquals(workout, workouts.observe(monday).first())
    }

    @Test
    fun `finds the labels of one Exercise on all dates but one, the latest one first`() = runTest {
        fun entry(id: String, exercise: Exercise, vararg labels: String): WorkoutEntry {
            val sets = labels.mapIndexed { index, it ->
                WorkoutSet("$id$index", listOf(PartValues()), label = it)
            }
            return WorkoutEntry(id, exercise.id, sets)
        }
        val wednesday = tuesday.plusDays(1)
        val workout = Workout(
            tuesday,
            listOf(entry("a", legCurl, "와이드", "내로우", ""), entry("b", plank, "본운동"))
        )
        workouts.edit(tuesday) { workout }
        workouts.edit(monday) { Workout(monday, listOf(entry("c", legCurl, "정리", "와 이드"))) }
        workouts.edit(wednesday) { Workout(wednesday, listOf(entry("d", legCurl, "준비"))) }

        val labels = listOf(monday, tuesday, wednesday, wednesday.plusDays(1)).map {
            workouts.observeLabels(legCurl.id, exceptDate = it).first()
        }

        val expected = listOf(
            listOf("준비", "내로우", "와이드"),
            listOf("준비", "와 이드", "정리"),
            listOf("내로우", "와이드", "정리"),
            listOf("준비", "내로우", "와이드", "정리")
        )
        assertEquals(expected, labels)
        assertEquals(listOf("본운동"), workouts.observeLabels(plank.id, monday).first())
    }

    @Test
    fun `knows whether a Workout is finished, and gives back how it was before`() = runTest {
        val workout = Workout(monday).add(legPress).add(legCurl)
        val set = workout.entries.first().sets.single()
        val before = workout.changeValue(set.id, legPress.columns.last(), 8).tick(set.id, legPress)
        workouts.edit(monday) { before }

        val given = workouts.edit(monday) { it?.finish() }
        assertEquals(before.finish(), workouts.observe(monday).first())

        workouts.edit(monday) { given.getOrThrow() }
        assertEquals(before, workouts.observe(monday).first())
    }

    @Test
    fun `an edit gets the saved Workout, and gives back how it was before`() = runTest {
        assertEquals(Result.success(null), workouts.edit(monday) { Workout(monday) })

        val before = workouts.edit(monday) { it?.add(legPress) }

        assertEquals(Result.success(Workout(monday)), before)
        workouts.edit(monday) { before.getOrThrow() }
        assertEquals(Workout(monday), workouts.observe(monday).first())
    }

    @Test
    fun `a date has one Workout, and other dates are not touched`() = runTest {
        workouts.edit(monday) { Workout(monday).add(legPress) }
        workouts.edit(tuesday) { Workout(tuesday) }

        workouts.edit(monday) { null }

        assertNull(workouts.observe(monday).first())
        assertEquals(Workout(tuesday), workouts.observe(tuesday).first())
        assertTrue(workouts.edit(monday) { Workout(tuesday) }.isFailure)
    }

    @Test
    fun `quick edits are saved one after the other`() = runTest {
        workouts.edit(monday) { Workout(monday).add(legPress) }

        val edits = (1..30).map { reps ->
            launch(start = CoroutineStart.UNDISPATCHED) {
                workouts.edit(monday) { saved ->
                    val entry = saved!!.entries.single()
                    val last = entry.sets.last()
                    saved.changeValue(last.id, legPress.columns.last(), reps).addSet(entry.id)
                }
            }
        }
        edits.forEach { it.join() }

        val sets = workouts.observe(monday).first()!!.entries.single().sets
        assertEquals((1..30) + 30, sets.map { it.values.single().reps })
    }

    @Test
    fun `an edit that fails changes nothing`() = runTest {
        val workout = Workout(monday).add(legPress)
        workouts.edit(monday) { workout }

        val unknown = newExercise("Wall sit", ExerciseType.Time, WeightUnit.Kg)
        val result = workouts.edit(monday) { it?.add(unknown) }

        assertTrue(result.isFailure)
        assertEquals(workout, workouts.observe(monday).first())
    }

    @Test
    fun `an edit cannot give the values of an entry to another Exercise`() = runTest {
        workouts.edit(monday) { Workout(monday).add(legPress) }
        val before = workouts.observe(monday).first()

        val result = workouts.edit(monday) { it?.withExercise(legCurl.id) }

        assertTrue(result.isFailure)
        assertEquals(before, workouts.observe(monday).first())
    }

    @Test
    fun `an edit that still has a merged Exercise is saved to the other one`() = runTest {
        workouts.edit(monday) { Workout(monday).add(legPress) }
        val late = checkNotNull(workouts.observe(monday).first())
        CatalogStore(database, writes).merge(from = legPress.id, into = legCurl.id).getOrThrow()

        workouts.edit(monday) { late.finish() }.getOrThrow()

        val expected = late.finish().withExercise(legCurl.id)
        assertEquals(expected, workouts.observe(monday).first())
    }

    private fun Workout.withExercise(id: String) =
        copy(entries = entries.map { it.copy(exerciseId = id) })

    @Test
    fun `knows every date with a Workout, in their order, and hears when one comes or goes`() =
        runTest {
            val lastYear = LocalDate.of(2026, 12, 31)
            val changes = mutableListOf<List<LocalDate>>()
            backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                workouts.observeDates().collect { changes += it }
            }
            suspend fun edit(date: LocalDate, workout: Workout?): List<LocalDate> {
                workouts.edit(date) { workout }.getOrThrow()
                return workouts.observeDates().first()
            }

            assertEquals(listOf(tuesday), edit(tuesday, Workout(tuesday)))
            assertEquals(listOf(lastYear, tuesday), edit(lastYear, Workout(lastYear)))
            // A change inside a Workout is none here, and neither is finishing it
            assertEquals(listOf(lastYear, tuesday), edit(tuesday, Workout(tuesday).add(plank)))
            assertEquals(listOf(lastYear), edit(tuesday, null))

            assertEquals(changes.distinct(), changes)
        }

    @Test
    fun `knows the Exercises in the order of their latest use`() = runTest {
        assertEquals(emptyList(), workouts.observeRecentExerciseIds().first())

        workouts.edit(tuesday) { Workout(tuesday).add(legPress) }
        workouts.edit(monday) { Workout(monday).add(legPress).add(legCurl) }
        assertEquals(
            listOf(legPress.id, legCurl.id),
            workouts.observeRecentExerciseIds().first()
        )

        workouts.edit(tuesday) { it?.add(legCurl) }
        assertEquals(
            listOf(legCurl.id, legPress.id),
            workouts.observeRecentExerciseIds().first()
        )
    }

    @Test
    fun `today is the date to log on`() = runTest {
        clock.time = tuesday.atTime(0, 0)

        assertEquals(tuesday, workouts.currentDate())
    }

    @Test
    fun `a Workout goes on past midnight, until it has not changed for 4 hours`() = runTest {
        clock.time = monday.atTime(23, 0)
        workouts.edit(monday) { Workout(monday) }
        clock.time = tuesday.atTime(1, 0)
        workouts.edit(monday) { it?.add(legPress) }

        clock.time = tuesday.atTime(5, 0)
        assertEquals(monday, workouts.currentDate())

        clock.time = tuesday.atTime(5, 1)
        assertEquals(tuesday, workouts.currentDate())
    }

    @Test
    fun `a Workout that was finished past midnight does not hold the date`() = runTest {
        clock.time = monday.atTime(23, 0)
        workouts.edit(monday) { Workout(monday) }
        clock.time = tuesday.atTime(0, 30)
        workouts.edit(monday) { it?.copy(finished = true) }
        assertEquals(tuesday, workouts.currentDate())

        // Edited again, it goes on
        workouts.edit(monday) { it?.reopen() }
        assertEquals(monday, workouts.currentDate())
    }

    @Test
    fun `a finished Workout does not hide an older one that is still going on`() = runTest {
        clock.time = monday.atTime(23, 0)
        workouts.edit(monday) { Workout(monday) }
        clock.time = tuesday.atTime(1, 0)
        workouts.edit(tuesday) { Workout(tuesday, finished = true) }

        assertEquals(monday, workouts.currentDate())
    }

    @Test
    fun `an Exercise in a Workout cannot be deleted`() = runTest {
        workouts.edit(monday) { Workout(monday).add(legPress) }
        val saved = workouts.observe(monday).first()

        assertFailsWith<SQLiteException> { deleteExercise(legPress.id) }
        deleteExercise(legCurl.id)

        assertEquals(saved, workouts.observe(monday).first())
        assertEquals(1, saved?.entries?.size)
    }

    private suspend fun deleteExercise(id: String) = database.useWriterConnection {
        it.executeSQL("DELETE FROM exercise WHERE id = '$id'")
    }

    @Test
    fun `an edit that changes nothing does not keep a Workout going`() = runTest {
        clock.time = monday.atTime(23, 0)
        workouts.edit(monday) { Workout(monday) }
        clock.time = tuesday.atTime(1, 0)
        workouts.edit(monday) { it }

        clock.time = tuesday.atTime(4, 0)

        assertEquals(tuesday, workouts.currentDate())
    }

    @Test
    fun `a Workout from a clock that was wrong does not hold the date`() = runTest {
        clock.time = monday.plusYears(1).atTime(18, 0)
        workouts.edit(monday.plusYears(1)) { Workout(monday.plusYears(1)) }

        clock.time = monday.atTime(18, 0)

        assertEquals(monday, workouts.currentDate())
    }
}
