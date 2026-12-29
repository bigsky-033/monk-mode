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
    val key = nameKey(text)
    val places = recentIds.withIndex().associate { (place, id) -> id to place }
    val found = filter { key in nameKey(it.name) }
        .sortedWith(compareBy({ places[it.id] ?: places.size }, { nameKey(it.name) }))
    val isTaken = found.any { nameKey(it.name) == key }
    return ExerciseSearch(found, newName = text.trim().takeIf { isName(it) && !isTaken })
}
