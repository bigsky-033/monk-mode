package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.HistoryRow
import com.bigsky033.monkmode.gymlog.domain.ValueType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.addSet
import com.bigsky033.monkmode.gymlog.domain.changeLabel
import com.bigsky033.monkmode.gymlog.domain.changeNoteOfEntry
import com.bigsky033.monkmode.gymlog.domain.changeNoteOfSet
import com.bigsky033.monkmode.gymlog.domain.changeType
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.markWarmUp
import com.bigsky033.monkmode.gymlog.domain.moveUp
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import com.bigsky033.monkmode.gymlog.domain.performedSets
import com.bigsky033.monkmode.gymlog.domain.removeSet
import com.bigsky033.monkmode.gymlog.domain.switchUnit
import com.bigsky033.monkmode.gymlog.domain.tick
import com.bigsky033.monkmode.gymlog.domain.untick
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

/**
 * Random Workouts, made with the rules of the app. The history has to be exactly what they say, and so has what is deleted
 * together with an Exercise.
 */
class RandomHistoryTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())

    // Always the same Workouts, so that a failure comes back
    private val random = Random(26)
    private val dates = List(60) { LocalDate.of(2027, 1, 4).minusDays(it * 3L) }

    private val squat = newExercise("Back squat", ExerciseType.WeightAndReps, Kg)
    private val pullover = newExercise("Pullover machine", ExerciseType.WeightAndReps, Lb)
    private val airSquat = newExercise("Air squat", ExerciseType.Reps, Kg)
    private val exercises = listOf(
        squat,
        pullover,
        airSquat,
        newExercise("Wall sit", ExerciseType.Time, Kg),
        newExercise("Elliptical", ExerciseType.Cardio, Kg),
        newExercise("Stretching", ExerciseType.Done, Kg),
        newSuperset(
            "Preacher curl + Hammer curl",
            listOf("Preacher", "Hammer").map { partOf(ExerciseType.WeightAndReps, Kg, it) },
            sharedWeight = true
        ),
        newSuperset(
            "Leg extension + Air squat + Wall sit",
            listOf(
                partOf(ExerciseType.WeightAndReps, Lb, "Leg extension"),
                partOf(ExerciseType.Reps, Kg, "Air squat"),
                partOf(ExerciseType.Time, Kg, "Wall sit")
            )
        )
    )

    @AfterTest
    fun close() = database.close()

    @Test
    fun `the history has exactly the performed Sets of all Workouts`() = runTest {
        exercises.forEach { catalog.save(it).getOrThrow() }
        dates.shuffled(random).forEach { date ->
            workouts.edit(date) { randomWorkout(date) }.getOrThrow()
        }
        assertHistories()

        dates.take(20).forEach { date ->
            workouts.edit(date) { workout ->
                val sets = checkNotNull(workout).entries.flatMap { it.sets }
                workout.removeSet(sets.first().id).untick(sets.last().id)
            }.getOrThrow()
        }
        catalog.merge(pullover.id, squat.id).getOrThrow()
        catalog.edit(airSquat.id) { it.changeType(ExerciseType.WeightAndReps, Lb) }.getOrThrow()
        assertHistories()
    }

    @Test
    fun `exactly that is deleted with an Exercise which the user was told before`() = runTest {
        exercises.forEach { catalog.save(it).getOrThrow() }
        dates.forEach { date ->
            val note = if (isTrue(1, 4)) "출장지" else ""
            workouts.edit(date) { randomWorkout(date).copy(note = note) }.getOrThrow()
        }

        val uses = exercises.shuffled(random).map { exercise ->
            val before = all()
            val use = catalog.observeUse(exercise.id).first()
            assertEquals(Result.success(true), catalog.delete(exercise.id, confirmed = use))

            val after = all()
            val gone = before.sets() - after.sets()
            assertEquals(before.sets(exercise), gone, exercise.name)
            assertEquals(gone.size, use.sets, exercise.name)
            assertEquals((before - after).size, use.workouts, exercise.name)
            val lost = before.map { it.date } - after.map { it.date }.toSet()
            assertEquals(lost.size, use.lostWorkouts, exercise.name)
            assertEquals(emptyList(), after.filter { it.isEmptyForNothing() }, exercise.name)
            use
        }
        assertTrue(uses.all { it.sets > 0 } && uses.sumOf { it.lostWorkouts } > 5, "$uses")
        assertEquals(0, all().sets().size)
    }

    private fun Workout.isEmptyForNothing() = finished && entries.isEmpty() && note.isEmpty()

    private suspend fun all() = dates.mapNotNull { workouts.observe(it).first() }.toSet()

    /** Those of one [exercise], or all of them. */
    private fun Set<Workout>.sets(exercise: Exercise? = null) = flatMap { it.entries }
        .filter { exercise == null || it.exerciseId == exercise.id }.flatMap { it.sets }.toSet()

    private suspend fun assertHistories() {
        val all = dates.map { checkNotNull(workouts.observe(it).first()) }
        val sizes = catalog.observeAll().first().map { exercise ->
            val expected = all.flatMap { workout ->
                workout.entries.filter { it.exerciseId == exercise.id }.flatMap { entry ->
                    entry.sets.filter { it.performed }
                        .map { HistoryRow(workout.date, entry.id, entry.note, it) }
                }
            }
            assertEquals(expected, workouts.observeHistory(exercise.id).first(), exercise.name)
            expected.size
        }
        assertTrue(sizes.all { it > 5 }, "$sizes")
    }

    private fun randomWorkout(date: LocalDate): Workout {
        val made = (1..random.nextInt(1, 6)).fold(Workout(date)) { workout, _ ->
            addRandomEntry(workout, exercises.random(random))
        }
        return if (isTrue(1, 2) && made.performedSets.isNotEmpty()) made.finish() else made
    }

    private fun addRandomEntry(before: Workout, exercise: Exercise): Workout {
        var workout = before.add(exercise)
        val entry = workout.entries.last().id
        repeat(random.nextInt(4)) { workout = workout.addSet(entry) }
        workout.entries.last().sets.forEach { workout = fillIn(workout, entry, it.id, exercise) }
        if (isTrue(1, 3)) workout = workout.changeNoteOfEntry(entry, "출장지")
        return if (isTrue(1, 3)) workout.moveUp(entry) else workout
    }

    private fun fillIn(before: Workout, entry: String, set: String, exercise: Exercise): Workout {
        var workout = before
        exercise.columns.forEach { column ->
            val hasNumber = column.type.isRequired || isTrue(4, 5)
            val number = if (hasNumber) random.nextInt(60) * 25 else null
            workout = workout.changeValue(set, column, number)
        }
        if (isTrue(1, 4)) workout = workout.markWarmUp(set, true)
        if (isTrue(1, 4)) workout = workout.changeLabel(set, "와이드", emptyList())
        if (isTrue(1, 4)) workout = workout.changeNoteOfSet(set, "벨트 없이")
        if (isTrue(5, 6)) workout = workout.tick(set, exercise)
        exercise.columns.filter { it.type == ValueType.Weight && isTrue(1, 4) }
            .forEach { workout = workout.switchUnit(entry, it) }
        return if (isTrue(1, 8)) workout.untick(set) else workout
    }

    private fun isTrue(times: Int, outOf: Int) = random.nextInt(outOf) < times
}
