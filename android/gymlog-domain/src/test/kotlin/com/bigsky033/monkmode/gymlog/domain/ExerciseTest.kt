package com.bigsky033.monkmode.gymlog.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExerciseTest {
    @Test
    fun `a new Exercise with a weight has a Default Unit`() {
        typesWithWeight.forEach { type ->
            val exercise = newExercise("Leg Press", type, WeightUnit.Lb)

            assertEquals(listOf(Part(type, WeightUnit.Lb)), exercise.parts)
        }
    }

    @Test
    fun `a new Exercise without a weight has no Default Unit`() {
        (ExerciseType.entries - typesWithWeight).forEach { type ->
            assertEquals(listOf(Part(type, null)), newExercise("Plank", type, WeightUnit.Kg).parts)
        }
    }

    private val typesWithWeight = setOf(ExerciseType.WeightAndReps, ExerciseType.WeightAndTime)

    @Test
    fun `an Exercise needs a name, and spaces are none`() {
        listOf("", " ", "\u3000\n").forEach { name ->
            assertFailsWith<IllegalArgumentException> {
                newExercise(name, ExerciseType.Reps, WeightUnit.Kg)
            }
        }
    }

    @Test
    fun `spaces around the name of a new Exercise are removed`() {
        assertEquals("레그 프레스", newExercise(" 레그 프레스\u3000", ExerciseType.Reps, WeightUnit.Kg).name)
    }

    @Test
    fun `every new Exercise has its own ID`() {
        val first = newExercise("Plank", ExerciseType.Time, WeightUnit.Kg)
        val second = newExercise("Plank", ExerciseType.Time, WeightUnit.Kg)

        assertNotEquals(first.id, second.id)
    }

    @Test
    fun `once used, only a weight can be added, to reps and to a time`() {
        val changes = ExerciseType.entries.flatMap { old ->
            ExerciseType.entries.filter { it != old && old.canBecome(it) }.map { old to it }
        }

        val expected = listOf(
            ExerciseType.Reps to ExerciseType.WeightAndReps,
            ExerciseType.Time to ExerciseType.WeightAndTime
        )
        assertEquals(expected, changes)
    }

    @Test
    fun `another type has a Default Unit only with a weight`() {
        val plank = newExercise("Plank", ExerciseType.Time, WeightUnit.Kg)

        val withWeight = plank.changeType(ExerciseType.WeightAndReps, WeightUnit.Lb)

        assertEquals(listOf(Part(ExerciseType.WeightAndReps, WeightUnit.Lb)), withWeight.parts)
        assertEquals(plank, withWeight.changeType(ExerciseType.Time, WeightUnit.Lb))
    }

    @Test
    fun `a Superset cannot lose its Parts to a new type`() {
        val superset = newSuperset("Box jump + Burpee", parts("Box jump", "Burpee"))

        assertFailsWith<IllegalArgumentException> {
            superset.changeType(ExerciseType.Reps, WeightUnit.Kg)
        }
    }

    @Test
    fun `a new Superset has its Parts, without spaces around the names`() {
        val parts = listOf(
            partOf(ExerciseType.WeightAndReps, WeightUnit.Lb, " Leg extension "),
            partOf(ExerciseType.Reps, WeightUnit.Lb, "Air squat"),
            partOf(ExerciseType.WeightAndReps, WeightUnit.Kg, "Back squat")
        )

        val superset = newSuperset(" Squat day ", parts)

        assertEquals("Squat day", superset.name)
        assertEquals(
            listOf(
                Part(ExerciseType.WeightAndReps, WeightUnit.Lb, "Leg extension"),
                Part(ExerciseType.Reps, null, "Air squat"),
                Part(ExerciseType.WeightAndReps, WeightUnit.Kg, "Back squat")
            ),
            superset.parts
        )
        assertTrue(superset.isSuperset)
        assertFalse(newExercise("Wall sit", ExerciseType.Time, WeightUnit.Kg).isSuperset)
    }

    @Test
    fun `a Superset needs two Parts, and each one its own name`() {
        listOf(
            parts("Box jump"),
            parts("Box jump", ""),
            parts(" ", "Burpee"),
            parts("Box jump", "Burpee", "box JUMP ")
        ).forEach {
            assertFailsWith<IllegalArgumentException>("$it") {
                newSuperset("Box jump + Burpee", it)
            }
        }
    }

    @Test
    fun `knows the first name that is there twice`() {
        assertNull(repeatedName(listOf("Box jump", "Burpee", "Air squat")))
        assertEquals(2, repeatedName(listOf("박스 점프", "버피", "박스점프", "버피")))
        assertEquals(1, repeatedName(listOf("", "", "Burpee")))
    }

    private fun parts(vararg names: String) =
        names.map { partOf(ExerciseType.Time, WeightUnit.Kg, it) }

    @Test
    fun `a new name replaces the old one, and the Aliases stay`() {
        val rdl = newExercise("바벨 RDL", ExerciseType.WeightAndReps, WeightUnit.Kg)
            .copy(aliases = listOf("루마니안 데드", "RDL"))

        val renamed = rdl.rename(" 바벨 루마니안 데드 ")

        assertEquals(rdl.copy(name = "바벨 루마니안 데드"), renamed)
    }

    @Test
    fun `an Alias that becomes the name is no Alias any more`() {
        val rdl = newExercise("바벨 RDL", ExerciseType.WeightAndReps, WeightUnit.Kg)
            .copy(aliases = listOf("루마니안 데드", "RDL"))

        assertEquals(listOf("루마니안데드", "RDL"), rdl.rename("루마니안데드").names)
    }
}
