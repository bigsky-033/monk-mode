package com.bigsky033.monkmode.gymlog.domain

/**
 * This Workout with only the Values that its Exercises have. [parts] has those of each Exercise, by its ID.
 *
 * An entry can come from a list that still has the Exercise with its type from before. Its other Values would never be on
 * a screen again, and an import refuses them. So they go, and each weight gets a unit, as in a new entry. A Set that now
 * misses a required Value is not performed. Then the Workout is not finished either, or nobody would see that Set again.
 *
 * A Workout whose Values fit stays exactly as it is.
 */
fun Workout.withFittingValues(parts: Map<String, List<Part>>): Workout {
    val withFitting = copy(
        entries = entries.map { entry ->
            val ofExercise = parts.getValue(entry.exerciseId)
            entry.copy(sets = entry.sets.map { it.withFittingValues(ofExercise) })
        }
    )
    val hasLostTick = withFitting.performedSets.size < performedSets.size
    val fitting = withFitting.copy(finished = finished && !hasLostTick)
    // A Backup asks for every Workout there is, and would hold all of them twice
    return if (fitting == this) this else fitting
}

/** Whether [withFittingValues] keeps all numbers and all ticks. A unit without a weight is no number. */
fun Workout.fitsTo(parts: Map<String, List<Part>>): Boolean =
    withFittingValues(parts).withoutUnits() == withoutUnits()

private fun Workout.withoutUnits() = copy(
    entries = entries.map { entry ->
        val sets = entry.sets.map { set ->
            set.copy(values = set.values.map { it.copy(unit = null, originalWeight = null) })
        }
        entry.copy(sets = sets)
    }
)

private fun WorkoutSet.withFittingValues(parts: List<Part>): WorkoutSet {
    val fitting = copy(values = values.zip(parts) { values, part -> values.fittingTo(part) })
    return fitting.copy(performed = performed && fitting.hasRequiredValues(parts))
}

private fun PartValues.fittingTo(part: Part): PartValues {
    val hasWeight = part.type.hasWeight
    val unit = if (hasWeight) unit ?: part.defaultUnit else null
    val fitting = part.type.values.fold(PartValues(unit = unit)) { fitting, type ->
        // Minutes are seconds, too, but there can be many more of them
        fitting.change(type, this[type]?.takeIf { it <= type.largest(unit) })
    }
    return fitting.copy(originalWeight = originalWeight.takeIf { hasWeight })
}
