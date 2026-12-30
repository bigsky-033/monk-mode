package com.bigsky033.monkmode.gymlog.ui.exercises

import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NewSupersetTest {
    private val start = NewSuperset()

    @Test
    fun `only Parts with a weight can share one, and then they have one unit`() {
        val inLb = start.changePart(2) { it.copy(name = "Pullover", unit = WeightUnit.Lb) }
        val superset = inLb.changePart(1) { it.copy(name = "Shrug") }
        assertTrue(superset.sharesWeight)
        assertEquals(WeightUnit.Kg, superset.sharedUnit)
        assertEquals(listOf(WeightUnit.Kg, WeightUnit.Kg), superset.units)
        assertEquals(
            listOf(WeightUnit.Lb, WeightUnit.Lb),
            superset.changeSharedUnit(WeightUnit.Lb).units
        )

        val separate = superset.copy(wantsSharedWeight = false)
        assertFalse(separate.sharesWeight)
        assertEquals(listOf(WeightUnit.Kg, WeightUnit.Lb), separate.units)

        val withoutWeight = superset.changePart(1) { it.copy(type = ExerciseType.Reps) }
        assertFalse(withoutWeight.canShareWeight || withoutWeight.sharesWeight)
        assertEquals(listOf(null, WeightUnit.Lb), withoutWeight.units)
        assertFalse(withoutWeight.toExercise("Superset").sharedWeight)
    }

    private val NewSuperset.units get() = toExercise("Superset").parts.map { it.defaultUnit }

    @Test
    fun `Parts can be added, and removed again down to two`() {
        val names = listOf("Air squat", "Pullover", "Wall sit")
        val three = names.zip(start.addPart().parts).fold(start.addPart()) { all, (name, part) ->
            all.changePart(part.id) { it.copy(name = name, type = ExerciseType.Time) }
        }

        val two = three.removePart(three.parts[1].id)

        assertEquals(
            listOf("Air squat", "Wall sit").map { Part(ExerciseType.Time, null, it) },
            two.toExercise("Air squat + Wall sit").parts
        )
        assertEquals(two, two.removePart(two.parts.first().id))
        val ids = two.addPart().parts.map { it.id }
        assertEquals(ids.distinct(), ids)
    }
}
