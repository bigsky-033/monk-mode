package com.bigsky033.monkmode.gymlog.domain

/**
 * A new Routine with this [name] and the Exercises of this finished Workout, in the same order. Its Targets say how
 * many Sets were done. What an entry has from another Routine stays behind: the rep range, the note, and the link.
 */
fun Workout.toRoutine(name: String): Routine = newRoutine(name).copy(
    entries = entries.map {
        RoutineEntry(newId(), it.exerciseId, targetSets = it.setsForTarget)
    }
)

/** Without the Warm-up Sets. Null when a Target cannot say the number. */
private val WorkoutEntry.setsForTarget: Int?
    get() = sets.count { !it.warmUp }.takeIf { it in 1..MOST_TARGET_SETS }
