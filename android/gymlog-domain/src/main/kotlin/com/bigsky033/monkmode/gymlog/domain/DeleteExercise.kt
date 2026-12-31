package com.bigsky033.monkmode.gymlog.domain

/**
 * What stays when the Exercises with these [ids] are deleted: everything but their entries. Null for a finished Workout
 * that had nothing else and has no note. One in progress stays, also without any entry.
 */
fun Workout.withoutExercises(ids: Set<String>): Workout? {
    val others = entries.filter { it.exerciseId !in ids }
    return when {
        others.size == entries.size -> this
        others.isEmpty() && finished && note.isEmpty() -> null
        else -> copy(entries = others)
    }
}

/** What stays when the Exercises with these [ids] are deleted. A Routine can also be empty. */
fun Routine.withoutExercises(ids: Set<String>): Routine {
    val others = entries.filter { it.exerciseId !in ids }
    return if (others.size == entries.size) this else copy(entries = others)
}
