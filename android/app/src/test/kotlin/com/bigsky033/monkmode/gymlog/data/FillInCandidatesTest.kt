package com.bigsky033.monkmode.gymlog.data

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
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest

class FillInCandidatesTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val routines = RoutineStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val monday = LocalDate.of(2027, 1, 4)

    private val pullover = newExercise("풀오버 머신", ExerciseType.WeightAndReps, Lb)
    private val airSquat = newExercise("에어 스쿼트", ExerciseType.Reps, Kg)
    private val curls = newSuperset(
        "프리처 컬 + 해머 컬",
        listOf(
            partOf(ExerciseType.WeightAndReps, Kg, "프리처"),
            partOf(ExerciseType.WeightAndReps, Lb, "해머")
        )
    )
    private val exercises = listOf(pullover, airSquat, curls)
    private val deadliftDay = routine("D", "데드리프트 데이")
    private val squatDay = routine("A", "스쿼트 데이")

    private val usual = PartValues(7_500, Lb, reps = 15)

    @BeforeTest
    fun createExercises() = runBlocking {
        exercises.forEach { catalog.save(it).getOrThrow() }
        listOf(deadliftDay, squatDay).forEach { routines.add(it).getOrThrow() }
    }

    @AfterTest
    fun close() = database.close()

    @Test
    fun `only earlier dates count, for each date`() = runTest {
        (0L..2).forEach { save(monday.plusDays(it), entry("$it", usual)) }

        assertEquals(listOf("1"), candidates(monday.plusDays(2)).map { it.id })
        assertEquals(listOf("0"), candidates(monday.plusDays(1)).map { it.id })
        assertEquals(emptyList(), candidates(monday))
    }

    @Test
    fun `the later one counts when a Workout has the Exercise twice`() = runTest {
        // The IDs would be in another order
        save(monday, entry("b", usual), entry("a", usual.copy(reps = 14)))

        assertEquals(listOf("a"), candidates().map { it.id })
    }

    @Test
    fun `each Routine and each unit has a candidate, the latest one first`() = runTest {
        val inKg = PartValues(3_200, Kg, reps = 15)
        save(monday, entry("0", usual, routine = squatDay))
        save(monday.plusDays(1), entry("1", usual, routine = deadliftDay))
        save(monday.plusDays(2), entry("2", usual, routine = deadliftDay))
        save(monday.plusDays(3), entry("3", inKg, routine = deadliftDay), entry("4", usual))

        val candidates = candidates()

        assertEquals(listOf("4", "3", "2", "0"), candidates.map { it.id })
        assertEquals(listOf(null, "D", "D", "A"), candidates.map { it.routineId })
    }

    /** Also when the earlier Workout is still in progress. */
    @Test
    fun `only performed Sets count, and an entry without any is passed over`() = runTest {
        val done = entry("0", usual, usual.copy(reps = 14))
        val half = done.copy(sets = done.sets + done.sets.last().copy(id = "c", performed = false))
        save(monday, half)
        val notDone = entry("1", usual).let { entry ->
            entry.copy(sets = entry.sets.map { it.copy(performed = false) })
        }
        save(monday.plusDays(1), notDone)

        assertEquals(listOf(done), candidates())
    }

    @Test
    fun `other Exercises are left out`() = runTest {
        save(monday, entry("0", usual))

        assertEquals(emptyList(), candidates(exercises = listOf(airSquat, curls)))
        assertEquals(emptyList(), candidates(exercises = emptyList()))
    }

    /** The rule only sees the candidates. It has to choose the same as if it saw everything. */
    @Test
    fun `with random Workouts, the candidates always have the right one`() = runTest {
        // Always the same Workouts, so that a failure comes back
        val random = Random(23)
        val saved = List(80) { monday.plusDays(it * 2L) }.map { date ->
            val entries = List(random.nextInt(5)) { random.entry("$date $it") }
            Workout(date, entries).also { new -> workouts.edit(date) { new }.getOrThrow() }
        }

        var filledIn = 0
        saved.forEach { (date) ->
            val all = saved.filter { it.date < date }.flatMap { it.entries }.reversed()
                .map { entry -> entry.copy(sets = entry.sets.filter { it.performed }) }
                .filter { it.sets.isNotEmpty() }
            val candidates = candidates(date)
            listOf(deadliftDay, squatDay).forEach { routine ->
                val expected = Workout(date).add(routine, exercises, all)
                val actual = Workout(date).add(routine, exercises, candidates)
                assertEquals(expected.rows(), actual.rows())
                filledIn += actual.entries.count { it.sets.first().values != emptyRow(it) }
            }
            exercises.forEach {
                val expected = Workout(date).add(it, all)
                assertEquals(expected.rows(), Workout(date).add(it, candidates).rows())
            }
        }
        assertTrue(filledIn > 300, "$filledIn")
    }

    private fun emptyRow(entry: WorkoutEntry) =
        Workout(monday).add(exercises.single { it.id == entry.exerciseId })
            .entries.single().sets.single().values

    private fun Workout.rows() = entries.map { entry -> entry.sets.map { it.copy(id = "") } }

    private fun Random.entry(id: String): WorkoutEntry {
        val exercise = exercises.random(this)
        val units = listOf(Kg, Lb)
        val sets = List(nextInt(1, 4)) { place ->
            val values = exercise.parts.map { part ->
                val unit = part.defaultUnit?.let { units.random(this) }
                val weight = unit?.let { nextInt(1, 20) * 100 }.takeIf { nextInt(3) > 0 }
                PartValues(weight, unit, reps = nextInt(1, 30))
            }
            WorkoutSet("$id $place", values, performed = nextInt(4) > 0, warmUp = nextBoolean())
        }
        val routineId = listOf(null, squatDay.id, deadliftDay.id).random(this)
        return WorkoutEntry(id, exercise.id, sets, routineId = routineId)
    }

    private fun routine(id: String, name: String) =
        Routine(id, name, exercises.map { RoutineEntry("$id ${it.name}", it.id) })

    private fun entry(id: String, vararg values: PartValues, routine: Routine? = null) =
        WorkoutEntry(
            id = id,
            exerciseId = pullover.id,
            sets = values.mapIndexed { place, it ->
                WorkoutSet("$id $place", listOf(it), performed = true)
            },
            routineId = routine?.id
        )

    private suspend fun save(date: LocalDate, vararg entries: WorkoutEntry) =
        workouts.edit(date) { Workout(date, entries.toList()) }.getOrThrow()

    private suspend fun candidates(
        before: LocalDate = monday.plusDays(7),
        exercises: List<Exercise> = this.exercises
    ) = workouts.fillInCandidates(exercises.map { it.id }.toSet(), before)
}
