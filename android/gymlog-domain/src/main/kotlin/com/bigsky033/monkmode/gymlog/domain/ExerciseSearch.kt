package com.bigsky033.monkmode.gymlog.domain

/** What a search in the catalog leads to. */
data class ExerciseSearch(
    /**
     * First the one with exactly the typed name, then the names that contain the text, then the ones that match only as
     * a half typed text. Within the last two groups, the recently used ones come first, and the others follow
     * alphabetically.
     */
    val found: List<Exercise>,
    /**
     * The name to offer for a new Exercise. Null when nothing was typed or an Exercise already has this name. A hidden
     * one does not count here, because creating it is the way to show that one again.
     */
    val newName: String?
)

/**
 * Finds the Exercises with [text] in their name. The last syllable of [text] can be half typed. Without a text, it
 * finds all, but never a hidden one. [recentIds] are the IDs of the recently used ones, with the latest first.
 */
fun List<Exercise>.search(text: String, recentIds: List<String> = emptyList()): ExerciseSearch {
    val typed = nameKey(text)
    val typedSteps = typingSteps(typed)
    val places = recentIds.withIndex().associate { (place, id) -> id to place }
    val found = filterNot { it.hidden }
        .map { nameKey(it.name) to it }
        .filter { (key) -> key.containsTyped(typedSteps) }
        .sortedWith(
            compareBy(
                { (key) -> key != typed },
                { (key) -> typed !in key },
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
