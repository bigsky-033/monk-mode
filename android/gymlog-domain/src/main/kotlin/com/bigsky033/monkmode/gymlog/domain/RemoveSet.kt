package com.bigsky033.monkmode.gymlog.domain

/** Removes the Set. If it is the only one of its entry, the entry goes too, because it has at least one. */
fun Workout.removeSet(setId: String): Workout = copy(
    entries = entries
        .map { entry -> entry.copy(sets = entry.sets.filter { it.id != setId }) }
        .filter { it.sets.isNotEmpty() }
)
