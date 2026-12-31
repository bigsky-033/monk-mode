package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeType
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.nameKey
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import com.bigsky033.monkmode.gymlog.domain.reopen
import com.bigsky033.monkmode.gymlog.domain.tick
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class EditExerciseTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val monday = LocalDate.of(2027, 1, 4)
    private val saved = Result.success(SaveResult.Saved)

    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
        .copy(aliases = listOf("바벨 스쿼트"), tags = setOf("하체"), fixedNote = "벨트")

    @AfterTest
    fun close() = database.close()

    @Test
    fun `changes everything that belongs to an Exercise, and no other one`() = runTest {
        val deadlift = newExercise("데드리프트", ExerciseType.WeightAndReps, WeightUnit.Kg)
            .copy(aliases = listOf("deadlift"), tags = setOf("하체"))
        catalog.save(squat)
        catalog.save(deadlift)
        val changed = Exercise(
            id = squat.id,
            name = "스쿼트",
            parts = listOf(Part(ExerciseType.WeightAndReps, WeightUnit.Lb)),
            aliases = listOf("squat", "백 스쿼트"),
            tags = setOf("하체", "바벨"),
            fixedNote = "",
            hidden = true
        )

        assertEquals(saved, catalog.edit(squat.id) { changed })

        assertEquals(setOf(changed, deadlift), exercises().toSet())
    }

    @Test
    fun `quick edits one after the other all count`() = runTest {
        catalog.save(squat)

        catalog.edit(squat.id) { it.copy(tags = it.tags + "바벨") }
        catalog.edit(squat.id) { it.copy(tags = it.tags + "헬스장") }

        assertEquals(setOf("하체", "바벨", "헬스장"), exercises().single().tags)
    }

    @Test
    fun `refuses a name or an Alias of another Exercise, says which one, and changes nothing`() =
        runTest {
            val rdl = newExercise("바벨 RDL", ExerciseType.WeightAndReps, WeightUnit.Kg)
                .copy(aliases = listOf("루마니안 데드"), hidden = true)
            catalog.save(squat)
            catalog.save(rdl)
            val taken = Result.success(SaveResult.NameTaken(rdl))

            // Two words, capitals, full-width letters, and Korean letters that are split up
            listOf("바벨rdl", "바벨 ＲＤＬ", "루마니안데드", "\u1105\u116E마니안 데드").forEach { name ->
                assertEquals(taken, catalog.edit(squat.id) { it.copy(name = name) }, name)
                assertEquals(
                    taken,
                    catalog.edit(squat.id) { it.copy(aliases = it.aliases + name, tags = setOf()) },
                    name
                )
            }

            assertEquals(setOf(squat, rdl), exercises().toSet())
        }

    @Test
    fun `refuses an Alias that the Exercise has already`() = runTest {
        catalog.save(squat)

        listOf("백스쿼트", "바벨스쿼트").forEach { name ->
            val result = catalog.edit(squat.id) { it.copy(aliases = it.aliases + name) }
            val taken = result.getOrThrow() as SaveResult.NameTaken
            assertEquals(squat.id, taken.by.id)
        }

        assertEquals(listOf(squat), exercises())
    }

    @Test
    fun `the database itself lets no two Exercises share a name`() = runTest {
        val plank = newExercise("플랭크", ExerciseType.Time, WeightUnit.Kg)
        catalog.save(squat)
        catalog.save(plank)
        val alias = "바벨스쿼트"
        val row = ExerciseNameRow(nameKey(alias), plank.id, alias, isMain = false, position = 1)

        assertFails { database.exercises().insertDetails(listOf(row), emptyList(), emptyList()) }
    }

    @Test
    fun `a name that was given up is free for another Exercise`() = runTest {
        catalog.save(squat)
        catalog.edit(squat.id) { it.copy(name = "스쿼트", aliases = emptyList()) }

        listOf("백 스쿼트", "바벨 스쿼트").forEach {
            val other = newExercise(it, ExerciseType.Reps, WeightUnit.Kg)
            assertEquals(saved, catalog.save(other))
        }
    }

    @Test
    fun `an edit of the Exercise leaves its Workouts as they are`() = runTest {
        catalog.save(squat)
        val before = workoutWith(squat, PartValues(6_250, WeightUnit.Kg, reps = 5))

        catalog.edit(squat.id) { it.copy(name = "스쿼트") }
        assertEquals(before, workout())

        catalog.edit(squat.id) { it.copy(hidden = true) }
        assertEquals(before, workout())

        catalog.edit(squat.id) {
            it.copy(parts = it.parts.map { it.copy(defaultUnit = WeightUnit.Lb) })
        }
        assertEquals(before, workout())
    }

    @Test
    fun `reps only can become weight and reps, and the old Sets then have no weight`() = runTest {
        val pullUp = newExercise("풀업", ExerciseType.Reps, WeightUnit.Kg)
        catalog.save(pullUp)
        val before = workoutWith(pullUp, PartValues(reps = 12))

        catalog.edit(pullUp.id) { it.changeType(ExerciseType.WeightAndReps, WeightUnit.Lb) }

        val part = Part(ExerciseType.WeightAndReps, WeightUnit.Lb)
        assertEquals(listOf(part), exercises().single().parts)
        // Only the unit for a weight that comes later is new
        val after = before.mapValues { it.copy(unit = WeightUnit.Lb) }
        assertEquals(after, workout())
        assertEquals(
            listOf(PartValues(null, WeightUnit.Lb, 12), PartValues(null, WeightUnit.Lb, null)),
            after.entries.map { it.sets.single().values.single() }
        )

        catalog.edit(pullUp.id) { it.changeType(ExerciseType.WeightAndReps, WeightUnit.Kg) }
        assertEquals(after, workout())

        // The Workout from before comes back, for example with an undo
        workouts.edit(monday) { before }
        assertEquals(before.mapValues { it.copy(unit = WeightUnit.Kg) }, workout())
    }

    @Test
    fun `time can become weight and time, and a finished Workout keeps everything`() = runTest {
        val plank = newExercise("플랭크", ExerciseType.Time, WeightUnit.Kg)
        catalog.save(plank)
        val values = listOf(PartValues(seconds = 45))
        val set = WorkoutSet("1", values, performed = true, label = "와이드", note = "벨트 없이")
        val warmUp = WorkoutSet("2", values, performed = true, warmUp = true)
        val entry = WorkoutEntry("a", plank.id, listOf(warmUp, set), note = "천천히 내려가기")
        val before = Workout(monday, listOf(entry), finished = true, note = "출장지 헬스장")
        workouts.edit(monday) { before }.getOrThrow()

        catalog.edit(plank.id) { it.changeType(ExerciseType.WeightAndTime, WeightUnit.Lb) }

        val part = Part(ExerciseType.WeightAndTime, WeightUnit.Lb)
        assertEquals(listOf(part), exercises().single().parts)
        // Only the unit for a weight that comes later is new
        assertEquals(before.mapValues { it.copy(unit = WeightUnit.Lb) }, workout())

        val weight = exercises().single().columns.first()
        workouts.edit(monday) { it!!.reopen().changeValue("1", weight, 1_000).finish() }
        assertEquals(
            listOf(
                PartValues(null, WeightUnit.Lb, seconds = 45),
                PartValues(1_000, WeightUnit.Lb, seconds = 45)
            ),
            workout()!!.entries.single().sets.map { it.values.single() }
        )
    }

    @Test
    fun `every other change of the type is refused once a Workout uses the Exercise`() = runTest {
        ExerciseType.entries.forEach { old ->
            val exercise = newExercise(old.name, old, WeightUnit.Kg)
            catalog.save(exercise)
            workouts.edit(monday) { (it ?: Workout(monday)).add(exercise) }

            ExerciseType.entries.filterNot { old.canBecome(it) }.forEach { new ->
                val result = catalog.edit(exercise.id) { it.changeType(new, WeightUnit.Kg) }
                assertTrue(result.isFailure, "$old to $new")
            }
            val twoParts = catalog.edit(exercise.id) {
                val part = it.parts.single()
                it.copy(parts = listOf(part.copy(name = "a"), part.copy(name = "b")))
            }
            assertTrue(twoParts.isFailure)
            assertTrue(exercise in exercises())
        }
    }

    @Test
    fun `the Parts and the Shared Weight are fixed once a Workout uses the Superset`() = runTest {
        val pullover = Part(ExerciseType.WeightAndReps, WeightUnit.Lb, "풀오버")
        val shrug = Part(ExerciseType.WeightAndReps, WeightUnit.Lb, "슈러그")
        val burpee = Part(ExerciseType.Reps, null, "버피")
        val superset = newSuperset("풀오버 + 슈러그 + 버피", listOf(pullover, shrug, burpee))
        catalog.save(superset)
        val changes = listOf<Exercise.() -> Exercise>(
            { copy(sharedWeight = true) },
            { copy(parts = listOf(pullover, shrug)) },
            { copy(parts = listOf(pullover)) },
            { copy(parts = parts + burpee.copy(name = "에어 스쿼트")) },
            { copy(parts = listOf(shrug, pullover, burpee)) },
            { copy(parts = listOf(pullover, shrug, burpee.copy(name = "에어 스쿼트"))) },
            {
                val timed = partOf(ExerciseType.Time, WeightUnit.Lb, "버피")
                copy(parts = listOf(pullover, shrug, timed))
            },
            // Allowed when it is the only Part
            {
                val withWeight = partOf(ExerciseType.WeightAndReps, WeightUnit.Lb, "버피")
                copy(parts = listOf(pullover, shrug, withWeight))
            }
        )
        // Possible until then
        changes.forEach { change ->
            assertEquals(saved, catalog.edit(superset.id) { superset.change() })
        }
        catalog.edit(superset.id) { superset }

        listOf(
            suspend { workouts.setUnsaved(Workout(monday).add(superset)) },
            suspend {
                workouts.setUnsaved(null)
                workouts.edit(monday) { Workout(monday).add(superset) }.getOrThrow()
            }
        ).forEach { use ->
            use()
            changes.forEachIndexed { index, change ->
                assertTrue(catalog.edit(superset.id) { it.change() }.isFailure, "Change $index")
            }
            assertEquals(listOf(superset), exercises())
        }

        val inKg = listOf(pullover, shrug.copy(defaultUnit = WeightUnit.Kg), burpee)
        val changed = superset.copy(name = "슈퍼세트", parts = inKg)
        assertEquals(saved, catalog.edit(superset.id) { changed })
        assertEquals(listOf(changed), exercises())
    }

    @Test
    fun `an unused Exercise can change to every type`() = runTest {
        catalog.save(squat)

        (ExerciseType.entries + ExerciseType.WeightAndReps).forEach { type ->
            val changed = squat.changeType(type, WeightUnit.Lb)
            assertEquals(saved, catalog.edit(squat.id) { it.changeType(type, WeightUnit.Lb) })
            assertEquals(listOf(changed), exercises())
        }
    }

    @Test
    fun `deletes an unused Exercise, and its names are free again`() = runTest {
        val plank = newExercise("플랭크", ExerciseType.Time, WeightUnit.Kg)
        catalog.save(squat)
        catalog.save(plank)
        workoutWith(plank, PartValues())

        assertEquals(Result.success(true), catalog.delete(squat.id))

        assertEquals(listOf(plank), exercises())
        val again = newExercise("바벨 스쿼트", ExerciseType.Reps, WeightUnit.Kg)
        assertEquals(saved, catalog.save(again))
    }

    @Test
    fun `does not delete an Exercise that a Workout uses, unless the user has agreed to it`() =
        runTest {
            catalog.save(squat)
            val before = workoutWith(squat, PartValues(6_250, WeightUnit.Kg, reps = 5))

            assertEquals(Result.success(false), catalog.delete(squat.id))
            // The database itself refuses it too
            assertFails { database.exercises().delete(squat.id) }

            assertEquals(listOf(squat), exercises())
            assertEquals(before, workout())

            workouts.edit(monday) { null }
            assertEquals(Result.success(true), catalog.delete(squat.id))
        }

    @Test
    fun `a Workout that is not saved yet counts too, for deleting and for the type`() = runTest {
        catalog.save(squat)
        workouts.setUnsaved(Workout(monday).add(squat))

        assertEquals(Result.success(false), catalog.delete(squat.id))
        val asTime = catalog.edit(squat.id) { it.changeType(ExerciseType.Time, WeightUnit.Kg) }
        assertTrue(asTime.isFailure)
        assertEquals(listOf(squat), exercises())
        assertTrue(catalog.observeIsInWorkout(squat.id).first())

        workouts.setUnsaved(null)
        assertFalse(catalog.observeIsInWorkout(squat.id).first())
        assertEquals(Result.success(true), catalog.delete(squat.id))
    }

    @Test
    fun `an Exercise that does not exist cannot be edited`() = runTest {
        assertTrue(catalog.edit("1") { squat }.isFailure)
        assertEquals(emptyList(), exercises())
    }

    /** One Set with [values] that is done, and one without any that is not. */
    private suspend fun workoutWith(exercise: Exercise, values: PartValues): Workout {
        workouts.edit(monday) {
            val (first, second) = Workout(monday).add(exercise).add(exercise).entries
            val set = first.sets.single().copy(values = listOf(values))
            Workout(monday, listOf(first.copy(sets = listOf(set)), second))
                .tick(set.id, exercise)
        }.getOrThrow()
        return checkNotNull(workout())
    }

    private fun Workout.mapValues(change: (PartValues) -> PartValues) = copy(
        entries = entries.map { entry ->
            entry.copy(sets = entry.sets.map { it.copy(values = it.values.map(change)) })
        }
    )

    private suspend fun workout() = workouts.observe(monday).first()

    private suspend fun exercises() = catalog.observeAll().first()
}
