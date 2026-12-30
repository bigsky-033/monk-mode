package com.bigsky033.monkmode.gymlog.domain

/**
 * Puts a new entry with [exercise] in the place of the entry. If that one has performed Sets, it stays right above, with
 * only those and its note. The Exercise that it has already changes nothing.
 */
fun Workout.swap(entryId: String, exercise: Exercise): Workout {
    val old = entries.find { it.id == entryId }
    if (old == null || old.exerciseId == exercise.id) return this
    val performed = old.copy(sets = old.sets.filter { it.performed })
    val inItsPlace =
        listOfNotNull(performed.takeIf { it.sets.isNotEmpty() }, newEntry(exercise))
    return copy(entries = entries.flatMap { if (it == old) inItsPlace else listOf(it) })
}
