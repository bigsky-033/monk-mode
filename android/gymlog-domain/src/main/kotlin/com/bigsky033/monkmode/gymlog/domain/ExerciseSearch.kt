package com.bigsky033.monkmode.gymlog.domain

/** What a search in the catalog leads to. */
data class ExerciseSearch(
    /** In alphabetical order. */
    val found: List<Exercise>,
    /** The name to offer for a new Exercise. Null when nothing was typed or an Exercise already has this name. */
    val newName: String?
)

/** Finds the Exercises with [text] in their name. Without a text, it finds all. */
fun List<Exercise>.search(text: String): ExerciseSearch {
    val key = nameKey(text)
    val found = filter { key in nameKey(it.name) }.sortedBy { nameKey(it.name) }
    val isTaken = found.any { nameKey(it.name) == key }
    return ExerciseSearch(found, newName = text.trim().takeUnless { key.isEmpty() || isTaken })
}
