package com.bigsky033.monkmode.gymlog.domain

/** What a search in the catalog leads to. */
data class ExerciseSearch(
    /**
     * First the one with exactly the typed name, then the ones with a name that contains the text, then the ones that
     * match only as a half typed text. An Alias counts like a name. Within the last two groups, the recently used ones
     * come first, and the others follow alphabetically.
     */
    val found: List<Exercise>,
    /**
     * The name to offer for a new Exercise. Null when nothing was typed or an Exercise already has this name. A hidden
     * one does not count here, because creating it is the way to show that one again.
     */
    val newName: String?
)

/**
 * Finds the Exercises with [text] in their name or in an Alias. The last syllable of [text] can be half typed. Without a
 * text, it finds all, but never a hidden one. [recentIds] are the IDs of the recently used ones, with the latest first.
 */
fun List<Exercise>.search(text: String, recentIds: List<String> = emptyList()): ExerciseSearch {
    val typed = nameKey(text)
    val typedSteps = typingSteps(typed)
    val places = recentIds.withIndex().associate { (place, id) -> id to place }
    val found = filterNot { it.hidden }
        .mapNotNull { exercise ->
            val keys = exercise.names.map(::nameKey)
            matchOf(keys, typed, typedSteps)?.let { Found(exercise, it, nameKey = keys.first()) }
        }
        .sortedWith(
            compareBy({ it.match }, { places[it.exercise.id] ?: places.size }, { it.nameKey })
        )
    val isTaken = found.any { it.match == Match.Exact }
    return ExerciseSearch(
        found = found.map { it.exercise },
        newName = text.trim().takeIf { isName(it) && !isTaken }
    )
}

private class Found(val exercise: Exercise, val match: Match, val nameKey: String)

/** The best one comes first. */
private enum class Match { Exact, Contains, HalfTyped }

/** How well the typed text matches the best of the names with these [keys]. */
private fun matchOf(keys: List<String>, typed: String, typedSteps: String): Match? = when {
    typed in keys -> Match.Exact
    keys.any { typed in it } -> Match.Contains
    keys.any { it.containsTyped(typedSteps) } -> Match.HalfTyped
    else -> null
}
