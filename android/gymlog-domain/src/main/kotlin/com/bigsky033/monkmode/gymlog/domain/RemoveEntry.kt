package com.bigsky033.monkmode.gymlog.domain

/** Removes the entry with all its Sets. Without any entry left, the Workout is still in progress. */
fun Workout.removeEntry(entryId: String): Workout =
    copy(entries = entries.filter { it.id != entryId })
