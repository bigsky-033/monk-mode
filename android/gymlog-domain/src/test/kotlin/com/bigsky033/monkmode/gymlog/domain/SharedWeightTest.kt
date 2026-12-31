package com.bigsky033.monkmode.gymlog.domain

import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SharedWeightTest {
    private val curls = superset(
        partOf(ExerciseType.WeightAndReps, Lb, "Preacher"),
        partOf(ExerciseType.WeightAndReps, Lb, "Hammer")
    )
    private val weight = curls.columns.first()

    @Test
    fun `it is one column in front of the other values`() {
        assertEquals(
            listOf(
                ValueColumn(ValueType.Weight, listOf(0, 1)),
                ValueColumn(ValueType.Reps, listOf(0)),
                ValueColumn(ValueType.Reps, listOf(1))
            ),
            curls.columns
        )
    }

    @Test
    fun `it has one Default Unit`() {
        assertEquals(Lb, curls.defaultUnitOf(weight))

        val inKg = curls.changeDefaultUnit(weight, Kg)

        assertEquals(listOf(Kg, Kg), inKg.parts.map { it.defaultUnit })
    }

    @Test
    fun `it leaves out a Part without a weight`() {
        val superset = superset(
            partOf(ExerciseType.Reps, Kg, "Air squat"),
            partOf(ExerciseType.WeightAndReps, Kg, "Pullover"),
            partOf(ExerciseType.WeightAndReps, Kg, "Shrug")
        )

        val set = log(superset, 900, 25, 11, 12)

        assertEquals(
            listOf(
                PartValues(reps = 25),
                PartValues(900, Kg, reps = 11),
                PartValues(900, Kg, reps = 12)
            ),
            set.values
        )
    }

    @Test
    fun `9, 11 and 12 is one weight and the reps of two Parts`() {
        val set = log(curls, 900, 11, 12)

        assertEquals(
            listOf(PartValues(900, Lb, reps = 11), PartValues(900, Lb, reps = 12)),
            set.values
        )
        assertEquals(listOf(900, 11, 12), curls.columns.map { set[it] })
    }

    @Test
    fun `it can be for the reps of one Part and for the time of another`() {
        val superset = superset(
            partOf(ExerciseType.WeightAndReps, Kg, "Shrug"),
            partOf(ExerciseType.WeightAndTime, Kg, "Wall sit")
        )

        val set = log(superset, 2_200, 15, 45)

        assertEquals(
            listOf(PartValues(2_200, Kg, reps = 15), PartValues(2_200, Kg, seconds = 45)),
            set.values
        )
        val inLb = workoutOf(set).switchUnit("entry", superset.columns.first())
        assertEquals(
            listOf(
                PartValues(4_900, Lb, reps = 15, originalWeight = 2_200),
                PartValues(4_900, Lb, seconds = 45, originalWeight = 2_200)
            ),
            inLb.set.values
        )
    }

    @Test
    fun `its unit and its Original Weight switch for all Parts together`() {
        val start = workoutOf(log(curls, 10_000, 11, 12))

        val switched = start.switchUnit("entry", weight)

        assertEquals(
            listOf(
                PartValues(4_500, Kg, reps = 11, originalWeight = 10_000),
                PartValues(4_500, Kg, reps = 12, originalWeight = 10_000)
            ),
            switched.set.values
        )
        assertEquals(Kg, switched.entries.single().unitOf(weight))
        assertEquals(start, switched.switchUnit("entry", weight))

        val typed = switched.changeValue("1", weight, 4_500).switchUnit("entry", weight)
        assertEquals(listOf(9_900, 9_900), typed.set.values.map { it.weight })
    }

    @Test
    fun `a new Superset has it in the Default Unit of its first weight`() {
        val superset = superset(
            partOf(ExerciseType.Reps, Kg, "Air squat"),
            partOf(ExerciseType.WeightAndReps, Lb, "Pullover"),
            partOf(ExerciseType.WeightAndReps, Kg, "Shrug")
        )

        assertEquals(listOf(null, Lb, Lb), superset.parts.map { it.defaultUnit })
    }

    @Test
    fun `it needs two Parts with a weight, and one unit`() {
        val withWeight = ExerciseType.WeightAndReps
        assertTrue(canShareWeight(listOf(withWeight, ExerciseType.Time, withWeight)))
        assertTrue(canShareWeight(listOf(withWeight, ExerciseType.WeightAndTime)))
        assertFalse(canShareWeight(listOf(withWeight, ExerciseType.Reps)))

        assertFailsWith<IllegalArgumentException> {
            superset(curls.parts.first(), partOf(ExerciseType.Reps, Lb, "Air squat"))
        }
        val inKg = curls.parts.last().copy(defaultUnit = Kg)
        assertFailsWith<IllegalArgumentException> {
            curls.copy(parts = listOf(curls.parts.first(), inKg))
        }
    }

    private fun superset(vararg parts: Part) =
        newSuperset("Superset", parts.toList(), sharedWeight = true)

    /** The Set after these [numbers] were entered in the columns of the [superset]. */
    private fun log(superset: Exercise, vararg numbers: Int): WorkoutSet {
        val empty = workoutOf(superset.parts.map { PartValues(unit = it.defaultUnit) })
        return superset.columns.zip(numbers.toList()).fold(empty) { workout, (column, number) ->
            workout.changeValue("1", column, number)
        }.set
    }

    private fun workoutOf(set: WorkoutSet) =
        Workout(LocalDate.of(2027, 1, 4), listOf(WorkoutEntry("entry", "a", listOf(set))))

    private fun workoutOf(values: List<PartValues>) = workoutOf(WorkoutSet("1", values))

    private val Workout.set get() = entries.single().sets.single()
}
