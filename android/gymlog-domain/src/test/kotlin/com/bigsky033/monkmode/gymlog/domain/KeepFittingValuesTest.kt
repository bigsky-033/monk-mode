package com.bigsky033.monkmode.gymlog.domain

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class KeepFittingValuesTest {
    private val monday = LocalDate.of(2027, 1, 4)
    private val time = OffsetDateTime.parse("2027-01-04T18:00:00+09:00")

    /** An Exercise with each type, all with the same ID. */
    private val exercises = ExerciseType.entries.map {
        newExercise("월 싯", it, WeightUnit.Lb).copy(id = "1")
    }

    @Test
    fun `nothing changes when all Values fit, however large they are`() {
        exercises.forEach { exercise ->
            val performed = workout(exercise, "9999", "9999.9", "9999.99")
            val open = performed.copy(entries = performed.entries.map { it.withOpenSet() })
            // A weight becomes the largest when its unit is switched
            val switched = exercise.columns.firstOrNull { it.type == ValueType.Weight }
                ?.let { open.switchUnit(open.entries.single().id, it) } ?: open

            // The app does not finish one with an open Set, but this is not the place to change that
            val finishedOpen = open.copy(finished = true)
            listOf(performed.finish(), open, switched, finishedOpen).forEach {
                assertSame(it, it.withFittingValues(exercise))
                assertTrue(it.fitsTo(exercise))
            }
        }
    }

    @Test
    fun `after any other type, an import accepts the Workout`() {
        exercises.forEach { before ->
            exercises.forEach { after ->
                listOf("5", "9999").forEach { text ->
                    val workout = workout(before, text)
                    listOf(workout, workout.finish(), Workout(monday).add(before)).forEach {
                        val fitting = it.withFittingValues(after)
                        val problem = importOf(after, fitting)
                        assertEquals(null, problem, "${before.type} $text as ${after.type}")
                        assertEquals(fitting, fitting.withFittingValues(after))
                    }
                }
            }
        }
    }

    @Test
    fun `a Value that both types have stays`() {
        val weightAndTime = workout(exercise(ExerciseType.WeightAndTime), "60")

        val timed = weightAndTime.withFittingValues(exercise(ExerciseType.Time))

        val set = timed.entries.single().sets.single()
        assertEquals(true to listOf(PartValues(seconds = 60)), set.performed to set.values)
        assertFalse(weightAndTime.fitsTo(exercise(ExerciseType.Time)))
    }

    @Test
    fun `without a required Value, a Set is open, and so is the Workout`() {
        val finished = workout(exercise(ExerciseType.Time), "60").changeNote("출장지 헬스장").finish()

        val after = finished.withFittingValues(exercise(ExerciseType.Reps))

        val set = after.entries.single().sets.single()
        assertEquals(false to listOf(PartValues()), set.performed to set.values)
        assertFalse(after.finished)
        assertEquals("출장지 헬스장", after.note)
        assertFalse(finished.fitsTo(exercise(ExerciseType.Reps)))
    }

    @Test
    fun `a lost tick alone does not fit either`() {
        val done = workout(exercise(ExerciseType.Done), "")

        assertFalse(done.fitsTo(exercise(ExerciseType.Reps)))
    }

    @Test
    fun `a new weight gets the Default Unit, and a unit alone is not missed`() {
        val reps = workout(exercise(ExerciseType.Reps), "5")
        val withWeight = reps.withFittingValues(exercise(ExerciseType.WeightAndReps))
        val values = PartValues(unit = WeightUnit.Lb, reps = 5)
        assertEquals(listOf(values), withWeight.entries.single().sets.single().values)

        assertTrue(reps.fitsTo(exercise(ExerciseType.WeightAndReps)))
        assertTrue(withWeight.fitsTo(exercise(ExerciseType.Reps)))
    }

    @Test
    fun `each Part of a Superset keeps its own Values`() {
        val parts = listOf("프리처" to ExerciseType.WeightAndReps, "해머" to ExerciseType.Time)
        val superset =
            newSuperset("컬", parts.map { (name, type) -> partOf(type, WeightUnit.Kg, name) })
        val workout = workout(superset, "12")

        assertEquals(workout, workout.withFittingValues(superset))
    }

    private fun exercise(type: ExerciseType) = exercises[type.ordinal]

    private val Exercise.type get() = parts.single().type

    private fun Workout.withFittingValues(exercise: Exercise) =
        withFittingValues(mapOf(exercise.id to exercise.parts))

    private fun Workout.fitsTo(exercise: Exercise) = fitsTo(mapOf(exercise.id to exercise.parts))

    /** With one performed Set, which has the first of these [texts] that can be typed into each of its fields. */
    private fun workout(exercise: Exercise, vararg texts: String): Workout {
        val workout = Workout(monday).add(exercise)
        val set = workout.entries.single().sets.single().id
        return exercise.columns.fold(workout) { typed, column ->
            val text = texts.last { column.type.accepts(it) }
            typed.changeValue(set, column, column.type.parse(text))
        }.tick(set, exercise).also { assertEquals(1, it.performedSets.size) }
    }

    private fun WorkoutEntry.withOpenSet() = copy(sets = sets + sets.single().toDoAgain())

    /** Why an import refuses a Backup with this [workout]. Null when it does not. */
    private fun importOf(exercise: Exercise, workout: Workout): BackupProblem? {
        val saved = SavedWorkout(workout, Instant.EPOCH)
        val backup = Backup(listOf(exercise), routines = emptyList(), workouts = listOf(saved))
        val file = encodeBackup(backup, time).encodeToByteArray()
        return (decodeBackup { file.inputStream() } as? DecodedBackup.Refused)?.problem
    }
}
