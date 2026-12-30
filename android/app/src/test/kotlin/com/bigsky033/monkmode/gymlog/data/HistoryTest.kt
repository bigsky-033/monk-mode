package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.HistoryRow
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.changeType
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import com.bigsky033.monkmode.gymlog.domain.rename
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest

class HistoryTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val monday = LocalDate.of(2027, 1, 4)
    private val squat = newExercise("Back squat", ExerciseType.WeightAndReps, Kg)
    private val duplicate = newExercise("Barbell squat", ExerciseType.WeightAndReps, Lb)
    private val airSquat = newExercise("Air squat", ExerciseType.Reps, Kg)
    private val curls = newSuperset(
        "Preacher curl + Hammer curl",
        listOf("Preacher", "Hammer").map { partOf(ExerciseType.WeightAndReps, Kg, it) },
        sharedWeight = true
    )

    @BeforeTest
    fun createExercises() = runBlocking {
        listOf(squat, duplicate, airSquat, curls).forEach { catalog.save(it).getOrThrow() }
    }

    @AfterTest
    fun close() = database.close()

    @Test
    fun `has every performed Set, the newest date first and each date in the order performed`() =
        runTest {
            val tuesday = monday.plusDays(1)
            // The IDs would be in another order
            val first = entry("z", set("9", performed = true), set("8"), set("7", performed = true))
            val second = entry("a", set("6", performed = true), note = "출장지 헬스장")
            val other = WorkoutEntry("b", airSquat.id, listOf(set("5", performed = true)))
            save(Workout(monday, listOf(entry("m", set("4", performed = true)))).finish())
            // In progress
            save(Workout(tuesday, listOf(first, other, second)))

            val expected = listOf(
                HistoryRow(tuesday, "z", "", set("9", performed = true)),
                HistoryRow(tuesday, "z", "", set("7", performed = true)),
                HistoryRow(tuesday, "a", "출장지 헬스장", set("6", performed = true)),
                HistoryRow(monday, "m", "", set("4", performed = true))
            )
            assertEquals(expected, history())
        }

    @Test
    fun `a Set keeps its label, its note, its warm-up mark and the values of all Parts`() =
        runTest {
            val values = listOf(PartValues(900, Kg, reps = 11), PartValues(900, Kg, reps = 12))
            val set = WorkoutSet("1", values, true, warmUp = true, "와이드", "벨트 없이")
            save(Workout(monday, listOf(WorkoutEntry("a", curls.id, listOf(set)))))

            assertEquals(listOf(set), history(curls.id).map { it.set })
        }

    @Test
    fun `comes again when a Set is ticked, and when the tick is taken away`() = runTest {
        save(Workout(monday, listOf(entry("a", set("1")))))
        assertEquals(emptyList(), history())

        save(Workout(monday, listOf(entry("a", set("1", performed = true)))))
        assertEquals(listOf("1"), history().map { it.set.id })

        save(Workout(monday, listOf(entry("a", set("1")))))
        assertEquals(emptyList(), history())
    }

    @Test
    fun `a new name and hiding the Exercise change nothing`() = runTest {
        save(Workout(monday, listOf(entry("a", set("1", performed = true)))))
        val before = history()

        catalog.edit(squat.id) { it.rename("Squat").copy(hidden = true) }.getOrThrow()

        assertEquals(1, before.size)
        assertEquals(before, history())
    }

    @Test
    fun `a merge brings the Sets of the other Exercise, with their own units`() = runTest {
        val inLb = WorkoutSet("1", listOf(PartValues(7_500, Lb, reps = 15)), performed = true)
        save(Workout(monday, listOf(WorkoutEntry("a", duplicate.id, listOf(inLb)))))
        save(Workout(monday.plusDays(1), listOf(entry("b", set("2", performed = true)))))

        catalog.merge(duplicate.id, squat.id).getOrThrow()

        assertEquals(listOf(set("2", performed = true), inLb), history().map { it.set })
        assertEquals(emptyList(), history(duplicate.id))
    }

    @Test
    fun `Sets from before the Exercise had a weight stay, without one`() = runTest {
        val before = WorkoutSet("1", listOf(PartValues(reps = 25)), performed = true)
        save(Workout(monday, listOf(WorkoutEntry("a", airSquat.id, listOf(before)))))

        catalog.edit(airSquat.id) { it.changeType(ExerciseType.WeightAndReps, Kg) }.getOrThrow()

        val values = history(airSquat.id).single().set.values
        assertEquals(listOf(PartValues(weight = null, unit = Kg, reps = 25)), values)
    }

    private suspend fun save(workout: Workout) = workouts.edit(workout.date) {
        workout
    }.getOrThrow()

    private suspend fun history(exerciseId: String = squat.id) =
        workouts.observeHistory(exerciseId).first()

    private fun entry(id: String, vararg sets: WorkoutSet, note: String = "") =
        WorkoutEntry(id, squat.id, sets.toList(), note)

    private fun set(id: String, performed: Boolean = false) =
        WorkoutSet(id, listOf(PartValues(6_250, Kg, reps = 5)), performed)
}
