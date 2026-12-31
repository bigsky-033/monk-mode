package com.bigsky033.monkmode.gymlog.domain

/**
 * The Sets of a new entry with the [exercise]. They are those of last time, without the ticks and the notes. Without a
 * last time, they are empty, and as many as the Target says.
 *
 * [earlier] has entries from before the Workout, the latest one first, with only their performed Sets. The latest one from
 * the same Routine counts first. But training once at another place, with other units, does not change what comes next. So
 * weights in the Default Unit count before all others.
 */
internal fun fillIn(
    exercise: Exercise,
    routineId: String?,
    targetSets: Int?,
    earlier: List<WorkoutEntry>
): List<WorkoutSet> {
    val entries = earlier.filter { it.exerciseId == exercise.id }
    val inDefaultUnit = entries.filter { it.isInDefaultUnit(exercise) }
    val fromRoutine = inDefaultUnit.find { routineId != null && it.routineId == routineId }
    val usual = fromRoutine ?: inDefaultUnit.firstOrNull()
    return when {
        // An empty weight can still have another unit
        usual != null -> usual.sets.map { it.toDoAgain().inDefaultUnit(exercise) }

        entries.isNotEmpty() -> entries.first().sets.map { it.toDoAgain() }

        else -> List(targetSets ?: 1) { newSet(exercise) }
    }.map { it.withoutOriginalWeight() }
}

/** Whether all its weights are. Without any weight, it is, too. */
private fun WorkoutEntry.isInDefaultUnit(exercise: Exercise) = sets.all { set ->
    set.values.zip(exercise.parts).all { (values, part) ->
        values.weight == null || values.unit == part.defaultUnit
    }
}

private fun WorkoutSet.inDefaultUnit(exercise: Exercise) =
    copy(values = values.zip(exercise.parts) { it, part -> it.copy(unit = part.defaultUnit) })

private fun newSet(exercise: Exercise) =
    WorkoutSet(newId(), exercise.parts.map { PartValues(unit = it.defaultUnit) })
