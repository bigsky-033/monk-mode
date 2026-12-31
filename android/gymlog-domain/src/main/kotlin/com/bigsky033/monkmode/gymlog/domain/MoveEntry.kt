package com.bigsky033.monkmode.gymlog.domain

/** Moves the entry one place up. The first one stays where it is. */
fun Workout.moveUp(entryId: String): Workout = move(entryId, places = -1)

/** Moves the entry one place down. The last one stays where it is. */
fun Workout.moveDown(entryId: String): Workout = move(entryId, places = 1)

private fun Workout.move(entryId: String, places: Int): Workout =
    copy(entries = entries.move(places) { it.id == entryId })

/** Moves the one that [isMoved] by this many [places] down, or up when they are negative, but never past the end. */
fun <T> List<T>.move(places: Int, isMoved: (T) -> Boolean): List<T> {
    val from = indexOfFirst(isMoved)
    val to = from + places
    if (from == -1 || to !in indices) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}
