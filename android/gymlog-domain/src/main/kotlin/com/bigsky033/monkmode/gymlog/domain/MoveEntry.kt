package com.bigsky033.monkmode.gymlog.domain

/** Moves the entry one place up. The first one stays where it is. */
fun Workout.moveUp(entryId: String): Workout = move(entryId, places = -1)

/** Moves the entry one place down. The last one stays where it is. */
fun Workout.moveDown(entryId: String): Workout = move(entryId, places = 1)

private fun Workout.move(entryId: String, places: Int): Workout {
    val from = entries.indexOfFirst { it.id == entryId }
    val to = from + places
    if (from == -1 || to !in entries.indices) return this
    return copy(entries = entries.toMutableList().apply { add(to, removeAt(from)) })
}
