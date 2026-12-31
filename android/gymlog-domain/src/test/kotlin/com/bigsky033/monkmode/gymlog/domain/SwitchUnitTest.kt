package com.bigsky033.monkmode.gymlog.domain

import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import java.time.LocalDate
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SwitchUnitTest {
    private val legPress = newExercise("leg press", ExerciseType.WeightAndReps, Lb)
    private val weightColumn = legPress.columns.first()
    private val repsColumn = legPress.columns.last()

    @Test
    fun `the column has the unit of the first Set without a tick, or else of the last one`() {
        val lbDone = set(100.0, Lb, performed = true)
        val kgDone = set(45.0, Kg, performed = true)

        assertEquals(Kg, workoutOf(lbDone, set(45.0, Kg), set(100.0, Lb)).columnUnit)
        assertEquals(Lb, workoutOf(kgDone, lbDone).columnUnit)
        assertNull(workoutOf(WorkoutSet("a", listOf(PartValues(reps = 8)))).columnUnit)
    }

    @Test
    fun `100 lb becomes 45 kg, and the reps stay`() {
        val values = workoutOf(set(100.0, Lb)).switched().sets.single().values.single()

        assertEquals(PartValues(4_500, Kg, reps = 8, originalWeight = 10_000), values)
    }

    @Test
    fun `a weight is rounded to the nearest whole number`() {
        assertEquals(listOf("105", "17", "2", "3"), toLb(47.5, 7.5, 1.13, 1.14))
        assertEquals(listOf("46", "2", "3", "41"), toKg(102.5, 5.5, 5.52, 90.25))

        (1..999_999).forEach {
            val exact = convert(it / 100.0, from = Kg, to = Lb)
            val whole = toLb(it / 100.0).single().toDouble()
            assertTrue(abs(whole - exact) <= 0.5 || whole == 1.0, "$it: $whole for $exact")
        }
    }

    @Test
    fun `a weight never becomes 0, and 0 stays 0`() {
        assertEquals(listOf("1", "1", "1", "0"), toKg(1.0, 0.5, 0.01, 0.0))
        assertEquals(listOf("1", "1", "0"), toLb(0.2, 0.01, 0.0))
    }

    @Test
    fun `the largest weight keeps all its digits`() {
        val start = workoutOf(set(9999.99, Kg))

        assertEquals(listOf("22046"), start.switched().weights)
        assertEquals(start, start.switched().switched())
    }

    @Test
    fun `an empty weight stays empty, and only its unit switches`() {
        val start = workoutOf(set(null, Lb))

        val switched = start.switched()

        assertEquals(PartValues(null, Kg, reps = 8), switched.sets.single().values.single())
        assertEquals(start, switched.switched())
    }

    @Test
    fun `a ticked Set keeps its value and its unit`() {
        val performed = set(102.5, Lb, performed = true)
        val start = workoutOf(performed, set(100.0, Lb), performed)

        val switched = start.switched()

        assertEquals(listOf("102.5", "45", "102.5"), switched.weights)
        assertEquals(listOf(Lb, Kg, Lb), switched.units)
        assertEquals(Kg, switched.columnUnit)
    }

    @Test
    fun `with all Sets ticked, nothing changes`() {
        val workout = workoutOf(set(100.0, Lb), set(102.5, Lb)).switched()
            .tick("1", legPress).tick("2", legPress)

        assertEquals(workout, workout.switched())
    }

    @Test
    fun `a time next to the weight stays, and counts for a tick as before`() {
        val plank = newExercise("Plank", ExerciseType.WeightAndTime, Lb)
        val (weight, seconds) = plank.columns
        val start = workoutOf(WorkoutSet("1", listOf(PartValues(10_000, Lb))))
        assertEquals(start, start.tick("1", plank))

        val timed = start.changeValue("1", seconds, 45)
        val switched = timed.switchUnit("entry", weight)

        val inKg = PartValues(4_500, Kg, seconds = 45, originalWeight = 10_000)
        assertEquals(inKg, switched.sets.single().values.single())
        assertEquals(Kg, switched.entries.single().unitOf(weight))
        assertEquals(timed, switched.switchUnit("entry", weight))
        val done = switched.tick("1", plank)
        assertTrue(done.sets.single().performed)
        assertEquals(done, done.switchUnit("entry", weight))
    }

    @Test
    fun `without a weight, nothing changes`() {
        val workout = workoutOf(WorkoutSet("a", listOf(PartValues(reps = 8))))

        assertEquals(workout, workout.switched())
    }

    @Test
    fun `switching one entry changes no other, and keeps the original weights there`() {
        val sets = listOf(set(100.0, Lb))
        val start = Workout(
            LocalDate.of(2027, 1, 4),
            listOf(WorkoutEntry("a", "leg press", sets), WorkoutEntry("b", "leg curl", sets))
        )

        val both = start.switchUnit("a", weightColumn).switchUnit("b", weightColumn)
        val onlyB = both.switchUnit("a", weightColumn)

        assertEquals(start.entries.first(), onlyB.entries.first())
        assertEquals(both.entries.last(), onlyB.entries.last())
        assertEquals(start, onlyB.switchUnit("b", weightColumn))
        assertEquals(start, start.switchUnit("unknown", weightColumn))
    }

    @Test
    fun `switching back restores the original weights, however often`() {
        val start =
            workoutOf(set(100.0, Lb), set(99.0, Lb), set(102.5, Lb), set(1.0, Lb), set(null, Lb))
        var workout = start

        repeat(5) {
            workout = workout.switched()
            assertEquals(listOf("45", "45", "46", "1", ""), workout.weights)
            workout = workout.switched()
            assertEquals(start, workout)
        }
    }

    @Test
    fun `a typed weight is converted, and the other Sets get their original one`() {
        val switched = workoutOf(set(100.0, Lb), set(100.0, Lb), set(100.0, Lb)).switched()

        val back = switched.typeWeight("2", 4_750).switched()

        assertEquals(listOf("100", "105", "100"), back.weights)
        // The typed one is an original now
        assertEquals(listOf("45", "47.5", "45"), back.switched().weights)
    }

    @Test
    fun `a weight counts as typed also when it is the same one again`() {
        val switched = workoutOf(set(100.0, Lb)).switched()

        assertEquals(listOf("99"), switched.typeWeight("1", 4_500).switched().weights)
    }

    @Test
    fun `an emptied weight stays empty`() {
        val switched = workoutOf(set(100.0, Lb)).switched()

        assertEquals(listOf(""), switched.typeWeight("1", null).switched().weights)
    }

    @Test
    fun `typing the reps keeps the original weight`() {
        val start = workoutOf(set(100.0, Lb))

        val back = start.switched().changeValue("1", repsColumn, 12).switched()

        assertEquals(start.changeValue("1", repsColumn, 12), back)
    }

    @Test
    fun `an added Set has the original weight of the one above`() {
        val switched = workoutOf(set(100.0, Lb)).switched()

        val back = switched.addSet(switched.entries.single().id).switched()

        assertEquals(listOf("100", "100"), back.weights)
    }

    @Test
    fun `a Set that lost its tick after the switch gets its original weight, too`() {
        val start = workoutOf(set(100.0, Lb), set(100.0, Lb))

        val back = start.switched().tick("2", legPress).switched()
        assertEquals(listOf("100" to Lb, "45" to Kg), back.weights.zip(back.units))

        val allKg = back.untick("2").switched()
        assertEquals(listOf("45" to Kg, "45" to Kg), allKg.weights.zip(allKg.units))
        assertEquals(start, allKg.switched())
    }

    @Test
    fun `with two weights in a Set, each one switches on its own`() {
        val parts = listOf(
            Part(ExerciseType.WeightAndReps, Lb, "Pullover"),
            Part(ExerciseType.WeightAndReps, Kg, "Shrug")
        )
        val (firstWeight, _, secondWeight) = Exercise("a", "Pullover + Shrug", parts).columns
        val values = listOf(PartValues(10_000, Lb, reps = 8), PartValues(2_000, Kg, reps = 10))
        val start = workoutOf(WorkoutSet("", values))

        val first = start.switchUnit("entry", firstWeight)
        val both = first.switchUnit("entry", secondWeight)

        val firstInKg = PartValues(4_500, Kg, reps = 8, originalWeight = 10_000)
        val secondInLb = PartValues(4_400, Lb, reps = 10, originalWeight = 2_000)
        assertEquals(listOf(firstInKg, values.last()), first.sets.single().values)
        assertEquals(listOf(firstInKg, secondInLb), both.sets.single().values)
        assertEquals(
            listOf(Kg, Lb),
            listOf(firstWeight, secondWeight).map { both.entries.single().unitOf(it) }
        )
        assertEquals(
            listOf(values.first(), secondInLb),
            both.switchUnit("entry", firstWeight).sets.single().values
        )
    }

    private fun toLb(vararg kg: Double) =
        workoutOf(*kg.map { set(it, Kg) }.toTypedArray()).switched().weights

    private fun toKg(vararg lb: Double) =
        workoutOf(*lb.map { set(it, Lb) }.toTypedArray()).switched().weights

    private fun set(weight: Double?, unit: WeightUnit, performed: Boolean = false) = WorkoutSet(
        id = "",
        values = listOf(PartValues(weight?.let { parseHundredths("$it") }, unit, reps = 8)),
        performed = performed
    )

    /** One entry with these Sets. Their IDs are 1, 2 and so on. */
    private fun workoutOf(vararg sets: WorkoutSet): Workout {
        val withIds = sets.mapIndexed { index, it -> it.copy(id = "${index + 1}") }
        val entry = WorkoutEntry("entry", "leg press", withIds)
        return Workout(LocalDate.of(2027, 1, 4), listOf(entry))
    }

    private fun Workout.switched() = switchUnit("entry", weightColumn)

    private fun Workout.typeWeight(setId: String, weight: Int?) =
        changeValue(setId, weightColumn, weight)

    private val Workout.columnUnit get() = entries.single().unitOf(weightColumn)

    private val Workout.sets get() = entries.single().sets

    private val Workout.weights
        get() = sets.map { it.values.single().weight?.let(::hundredthsText).orEmpty() }

    private val Workout.units get() = sets.map { it.values.single().unit }
}
