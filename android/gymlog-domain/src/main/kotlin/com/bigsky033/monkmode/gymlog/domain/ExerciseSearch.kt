package com.bigsky033.monkmode.gymlog.domain

/** What a search in the catalog leads to. */
data class ExerciseSearch(
    /** The one with exactly the typed name, then the recently used ones, then the others in alphabetical order. */
    val found: List<Exercise>,
    /** The name to offer for a new Exercise. Null when nothing was typed or an Exercise already has this name. */
    val newName: String?
)

/**
 * Finds the Exercises with [text] in their name. The last syllable of [text] can be half typed. Without a text, it
 * finds all. [recentIds] are the IDs of the recently used ones, with the latest first.
 */
fun List<Exercise>.search(text: String, recentIds: List<String> = emptyList()): ExerciseSearch {
    val typed = nameKey(text)
    val typedSteps = typingSteps(typed)
    val places = recentIds.withIndex().associate { (place, id) -> id to place }
    val found = map { nameKey(it.name) to it }
        .filter { (key) -> key.containsTyped(typedSteps) }
        .sortedWith(
            compareBy(
                { (key) -> key != typed },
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
