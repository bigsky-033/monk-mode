package com.bigsky033.monkmode.gymlog.domain

/** What a search in the catalog leads to. */
data class ExerciseSearch(
    /** In alphabetical order, after the recently used ones. */
    val found: List<Exercise>,
    /** The name to offer for a new Exercise. Null when nothing was typed or an Exercise already has this name. */
    val newName: String?
)

/**
 * Finds the Exercises with [text] in their name. Without a text, it finds all. The ones with an ID in [recentIds] come
 * first, in that order.
 */
fun List<Exercise>.search(text: String, recentIds: List<String> = emptyList()): ExerciseSearch {
    val typed = nameKey(text)
    val places = recentIds.withIndex().associate { (place, id) -> id to place }
    val found = map { nameKey(it.name) to it }
        .filter { (key) -> typed in key }
        .sortedWith(
            compareBy(
                { (_, exercise) -> places[exercise.id] ?: places.size },
                { (key) -> key }
            )
        )
    val isTaken = found.any { (key) -> key == typed }
    return ExerciseSearch(
        found = found.map { (_, exercise) -> exercise },
        newName = text.trim().takeIf { isName(it) && !isTaken }
    )
}
