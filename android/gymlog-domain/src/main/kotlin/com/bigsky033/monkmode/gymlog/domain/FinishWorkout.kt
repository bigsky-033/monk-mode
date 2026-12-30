package com.bigsky033.monkmode.gymlog.domain

/** The Sets of all entries that count as training done. */
val Workout.performedSets: List<WorkoutSet>
    get() = entries.flatMap { it.sets }.filter { it.performed }

/**
 * Keeps only the [performedSets], and the entries that have one. Without any, nothing changes.
 *
 * The [PartValues.originalWeight] goes too. It is only there to switch back while the Workout is in progress.
 */
fun Workout.finish(): Workout {
    if (performedSets.isEmpty()) return this
    val performed = entries.map { entry ->
        entry.copy(sets = entry.sets.filter { it.performed }.map { it.withoutOriginalWeight() })
    }
    return copy(entries = performed.filter { it.sets.isNotEmpty() }, finished = true)
}

/**
 * What stays of a Workout that the user has forgotten to finish. Null when nothing is ticked, so nothing was done. But
 * what the user has written must not get lost, so a Workout with a note stays as it is.
 */
fun Workout.finishForgotten(): Workout? = when {
    performedSets.isNotEmpty() -> finish()
    hasNote -> this
    else -> null
}

private val Workout.hasNote: Boolean
    get() = (entries.flatMap { it.sets.map(WorkoutSet::note) + it.note } + note)
        .any { it.isNotEmpty() }

private fun WorkoutSet.withoutOriginalWeight() =
    copy(values = values.map { it.copy(originalWeight = null) })

/** Makes a finished Workout one in progress again, with everything it has. */
fun Workout.reopen(): Workout = copy(finished = false)
