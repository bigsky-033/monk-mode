package com.bigsky033.monkmode.gymlog.domain

import kotlin.math.roundToInt

/** The unit of the Part's weight, also when the [column] is the one of its reps. Null for a Part without a weight. */
fun WorkoutSet.unitOf(column: ValueColumn): WeightUnit? = values[column.parts.first()].unit

/** The one of the first Set without a tick, or else of the last one. It is shown above a [column] of weights. */
fun WorkoutEntry.unitOf(column: ValueColumn): WeightUnit? =
    (sets.find { !it.performed } ?: sets.last()).unitOf(column)

/**
 * Switches the weights in one [column] of an entry to the other unit, in the Sets without a tick. They are converted to
 * a whole number, as a starting point for the user.
 *
 * Converting twice would turn 100 lb into 45 kg and then into 99 lb. So switching back restores the
 * [PartValues.originalWeight].
 */
fun Workout.switchUnit(entryId: String, column: ValueColumn): Workout =
    copy(entries = entries.map { if (it.id == entryId) it.switchUnit(column) else it })

private fun WorkoutEntry.switchUnit(column: ValueColumn): WorkoutEntry {
    val from = unitOf(column) ?: return this
    return copy(
        sets = sets.map { set ->
            // Without its tick again, a Set can have the other unit already
            val switches = !set.performed && set.unitOf(column) == from
            if (switches) set.change(column) { it.switchFrom(from) } else set
        }
    )
}

private fun PartValues.switchFrom(unit: WeightUnit): PartValues {
    val other = if (unit == WeightUnit.Kg) WeightUnit.Lb else WeightUnit.Kg
    if (originalWeight != null) {
        return copy(weight = originalWeight, unit = other, originalWeight = null)
    }
    val converted = weight?.let { convertToWhole(it, unit, other) }
    return copy(weight = converted, unit = other, originalWeight = weight)
}

/** Both weights are in hundredths. Only 0 becomes 0, because that means no weight at all. */
private fun convertToWhole(hundredths: Int, from: WeightUnit, to: WeightUnit): Int {
    val whole = convert(hundredths / 100.0, from, to).roundToInt()
    return if (hundredths == 0) 0 else maxOf(whole, 1) * 100
}
