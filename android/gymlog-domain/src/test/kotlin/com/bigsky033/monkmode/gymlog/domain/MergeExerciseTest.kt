package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlin.test.assertSame

class MergeExerciseTest {
    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
        .copy(aliases = listOf("back squat"), tags = setOf("바벨"), fixedNote = "벨트")
    private val duplicate = newExercise("스쿼트", ExerciseType.WeightAndReps, WeightUnit.Lb)
        .copy(aliases = listOf("squat", "바벨 스쿼트"), tags = setOf("하체"), fixedNote = "안장 4칸")

    @Test
    fun `the name and the Aliases of the removed one become Aliases`() {
        val names = listOf("백 스쿼트", "back squat", "스쿼트", "squat", "바벨 스쿼트")

        assertEquals(names, squat.mergeWith(duplicate).names)
    }

    @Test
    fun `the Tags of both are there, and none twice`() {
        val tags = setOf("바 벨", "하체", "맨몸")

        val merged = squat.addTag("하체").mergeWith(duplicate.copy(tags = tags))

        assertEquals(setOf("바벨", "하체", "맨몸"), merged.tags)
    }

    @Test
    fun `everything else stays as it is, also the Default Unit and that it is hidden`() {
        listOf(squat, squat.copy(hidden = true)).forEach {
            val merged = it.mergeWith(duplicate.copy(hidden = !it.hidden))

            assertEquals(
                it.copy(
                    aliases = merged.aliases,
                    tags = merged.tags,
                    fixedNote = merged.fixedNote
                ),
                merged
            )
        }
    }

    @Test
    fun `the Fixed Note of the removed one goes below the other`() {
        assertEquals("벨트\n안장 4칸", mergeNotes("벨트", "안장 4칸"))
        assertEquals("벨트\n안장 4칸\n62.5kg", mergeNotes("벨트\n", " 안장 4칸\n62.5kg "))
    }

    @Test
    fun `an empty Fixed Note changes nothing`() {
        assertEquals("", mergeNotes("", " \n"))
        assertEquals(" 벨트\n", mergeNotes(" 벨트\n", " "))
        assertEquals("안장 4칸", mergeNotes("", "안장 4칸"))
    }

    @Test
    fun `a Fixed Note that the other one contains is not there twice`() {
        assertEquals("벨트", mergeNotes("벨트", " 벨트"))
        assertEquals("벨트\n안장 4칸\n62.5kg", mergeNotes("벨트\n안장 4칸\n62.5kg", "안장 4칸\n62.5kg"))
        assertEquals("벨트\n안장 4칸", mergeNotes("안장 4칸", "벨트\n안장 4칸"))
    }

    @Test
    fun `no line of a Fixed Note is lost when only a part of it is in the other one`() {
        assertEquals("4칸\n벨트\n안장\n4칸", mergeNotes("4칸\n벨트", "안장\n4칸"))
        assertEquals("안장 4칸\n안장 4", mergeNotes("안장 4칸", "안장 4"))
    }

    private fun mergeNotes(note: String, removed: String) =
        squat.copy(fixedNote = note).mergeWith(duplicate.copy(fixedNote = removed)).fixedNote

    @Test
    fun `Exercises with one Part fit together only when they have the same type`() {
        ExerciseType.entries.forEach { one ->
            ExerciseType.entries.forEach { other ->
                val expected = MergeProblem.Types.takeIf { one != other }
                val exercise = newExercise("데드리프트", one, WeightUnit.Kg)

                assertEquals(
                    expected,
                    exercise.mergeProblem(newExercise("deadlift", other, WeightUnit.Lb)),
                    "$one into $other"
                )
            }
        }
    }

    @Test
    fun `Supersets need the same types in the same order`() {
        val jumps = superset(ExerciseType.Reps, ExerciseType.Time)

        assertNull(jumps.mergeProblem(superset(ExerciseType.Reps, ExerciseType.Time)))
        listOf(
            superset(ExerciseType.Time, ExerciseType.Reps),
            superset(ExerciseType.Reps, ExerciseType.Reps)
        ).forEach { assertEquals(MergeProblem.Types, jumps.mergeProblem(it)) }
    }

    @Test
    fun `Exercises with different numbers of Parts do not fit together`() {
        val two = superset(ExerciseType.Reps, ExerciseType.Reps)
        val three = superset(ExerciseType.Reps, ExerciseType.Reps, ExerciseType.Reps)
        val one = newExercise("버피", ExerciseType.Reps, WeightUnit.Kg)

        listOf(one to two, two to one, two to three).forEach { (from, into) ->
            assertEquals(MergeProblem.PartCount, from.mergeProblem(into))
        }
    }

    @Test
    fun `a Shared Weight does not fit to separate weights, but its unit can differ`() {
        val curls = superset(ExerciseType.WeightAndReps, ExerciseType.WeightAndReps)
        val shared = curls.copy(sharedWeight = true)
        val inLb = shared.copy(parts = shared.parts.map { it.copy(defaultUnit = WeightUnit.Lb) })

        assertEquals(MergeProblem.SharedWeight, curls.mergeProblem(shared))
        assertEquals(MergeProblem.SharedWeight, shared.mergeProblem(curls))
        assertNull(shared.mergeProblem(inLb))
    }

    @Test
    fun `Parts with the same names have to be in the same order`() {
        listOf(
            listOf("프리처", "해머") to listOf("해머", "프리처"),
            // Only two of three are swapped
            listOf("월 싯", "프리처", "해머") to listOf("월 싯", "해머", "프리처"),
            // Only one is in both
            listOf("프리처", "해머") to listOf("해머", "월 싯"),
            listOf("프리처", "해머") to listOf("Hammer", "프 리 처"),
            listOf("Preacher", "Hammer") to listOf("hammer ", "프리처")
        ).forEach { (one, other) ->
            assertEquals(MergeProblem.PartOrder, reps(one).mergeProblem(reps(other)), "$one")
            assertEquals(MergeProblem.PartOrder, reps(other).mergeProblem(reps(one)), "$other")
        }
    }

    @Test
    fun `at the same position, a Part can have another name`() {
        listOf(
            listOf("프리처", "해머") to listOf("프리처", "해머"),
            listOf("Preacher", "Hammer") to listOf("preacher", "HAM MER"),
            listOf("프리처", "해머") to listOf("프리처", "Hammer"),
            listOf("프리처", "해머") to listOf("Preacher", "Hammer")
        ).forEach { (one, other) ->
            assertNull(reps(one).mergeProblem(reps(other)), "$one")
            assertNull(reps(other).mergeProblem(reps(one)), "$other")
        }
    }

    private fun reps(partNames: List<String>) =
        newSuperset("컬", partNames.map { partOf(ExerciseType.Reps, WeightUnit.Kg, it) })

    @Test
    fun `the names of the Parts stay`() {
        val curls = superset(ExerciseType.WeightAndReps, ExerciseType.WeightAndReps)
        val named = curls.copy(
            id = "1",
            name = "프리처 컬 + 해머 컬",
            parts = curls.parts.zip(listOf("프리처", "해머")) { part, name -> part.copy(name = name) }
        )

        assertEquals(named.parts, named.mergeWith(curls).parts)
    }

    @Test
    fun `Exercises that do not fit together are not merged`() {
        val timed = newExercise("월 싯", ExerciseType.Time, WeightUnit.Kg)

        assertFails { squat.mergeWith(timed) }
    }

    @Test
    fun `a Workout has the Exercise that is left instead of each removed one`() {
        val curls = superset(ExerciseType.WeightAndReps, ExerciseType.WeightAndReps)
        val workout = Workout(LocalDate.of(2027, 1, 4), note = "출장지 헬스장")
            .add(duplicate).add(curls).add(squat).add(duplicate)

        val after = workout.withRemainingExercises(mapOf(duplicate.id to squat.id))

        val ids = listOf(squat.id, curls.id, squat.id, squat.id)
        assertEquals(ids, after.entries.map { it.exerciseId })
        val withIdsFromBefore = after.entries.zip(workout.entries) { new, old ->
            new.copy(exerciseId = old.exerciseId)
        }
        assertEquals(workout, after.copy(entries = withIdsFromBefore))
        assertEquals(workout, workout.withRemainingExercises(emptyMap()))
    }

    @Test
    fun `a Routine has the Exercise that is left instead of each removed one`() {
        val deadlift = newExercise("데드리프트", ExerciseType.WeightAndReps, WeightUnit.Kg)
        val routine = Routine(
            id = "1",
            name = "스쿼트 데이",
            entries = listOf(
                RoutineEntry("a", duplicate.id, 4, "5", "벨트 없이"),
                RoutineEntry("b", deadlift.id, 4),
                RoutineEntry("c", squat.id),
                RoutineEntry("d", duplicate.id)
            )
        )

        val after = routine.withRemainingExercises(mapOf(duplicate.id to squat.id))

        val expected = routine.entries.zip(listOf(squat, deadlift, squat, squat)) { entry, left ->
            entry.copy(exerciseId = left.id)
        }
        assertEquals(routine.copy(entries = expected), after)
        assertSame(after, after.withRemainingExercises(mapOf(duplicate.id to squat.id)))
    }

    private fun superset(vararg types: ExerciseType) = newSuperset(
        name = "컬",
        parts = types.mapIndexed { place, it -> partOf(it, WeightUnit.Kg, "동작 $place") }
    )
}
