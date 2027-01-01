package com.bigsky033.monkmode.gymlog.domain

/** Why the Sets of an Exercise cannot move to another one. */
enum class MergeProblem {
    /** They have different numbers of Parts. */
    PartCount,

    /** The Parts have different types, or the same ones in another order. */
    Types,

    /** The Parts of only one of them share a weight. */
    SharedWeight,

    /** Both have a Part with the same name, but at different positions. */
    PartOrder
}

/**
 * Why this Exercise cannot be merged into [other]. Null when it can.
 *
 * The Sets only know the positions of the Parts. So another name at the same position is fine, but with another order,
 * the values of one Part would become those of another.
 */
fun Exercise.mergeProblem(other: Exercise): MergeProblem? = when {
    parts.size != other.parts.size -> MergeProblem.PartCount
    parts.map { it.type } != other.parts.map { it.type } -> MergeProblem.Types
    sharedWeight != other.sharedWeight -> MergeProblem.SharedWeight
    !hasPartsInOrderOf(other) -> MergeProblem.PartOrder
    else -> null
}

private fun Exercise.hasPartsInOrderOf(other: Exercise): Boolean {
    val otherNames = other.parts.map { nameKey(it.name) }
    return parts.map { nameKey(it.name) }.withIndex().none { (position, name) ->
        name in otherNames && name != otherNames[position]
    }
}

/**
 * This Exercise after [removed] was merged into it. It has the names of that one as Aliases, and also its Tags and its
 * Fixed Note. Everything else stays as it is.
 */
fun Exercise.mergeWith(removed: Exercise): Exercise {
    require(removed.mergeProblem(this) == null) { "Its Sets do not fit" }
    return removed.tags.fold(this, Exercise::addTag).copy(
        aliases = aliases + removed.names,
        fixedNote = joinNotes(fixedNote, removed.fixedNote)
    )
}

/**
 * This Workout after some Exercises were merged. [remaining] has the ID of each removed one, and with it the ID of the one
 * that is left. The entries then belong to that one, and nothing else about them changes.
 */
fun Workout.withRemainingExercises(remaining: Map<String, String>): Workout =
    copy(entries = entries.map { it.copy(exerciseId = remaining[it.exerciseId] ?: it.exerciseId) })

/** The same for a Routine. It is the very same one when it has none of them. */
fun Routine.withRemainingExercises(remaining: Map<String, String>): Routine {
    if (entries.none { it.exerciseId in remaining }) return this
    return copy(
        entries = entries.map { it.copy(exerciseId = remaining[it.exerciseId] ?: it.exerciseId) }
    )
}

/** Both notes below each other, or only the longer one when it has every line of the other one together. */
private fun joinNotes(first: String, second: String): String = when {
    second.isPartOf(first) -> first
    first.isPartOf(second) -> second
    else -> "${first.trim()}\n${second.trim()}"
}

private fun String.isPartOf(other: String) = isBlank() || "\n${trim()}\n" in "\n${other.trim()}\n"
