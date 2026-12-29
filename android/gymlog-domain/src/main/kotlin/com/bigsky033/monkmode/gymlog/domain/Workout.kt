package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import java.util.UUID

/** Everything trained on one calendar date. The date identifies it. */
data class Workout(val date: LocalDate, val entries: List<WorkoutEntry> = emptyList())

/** One [Exercise] as it appears in one [Workout]. It has at least one Set. */
data class WorkoutEntry(val id: String, val exerciseId: String, val sets: List<WorkoutSet>)

/** One effort within a [WorkoutEntry]. Only a [performed] one counts as training done. */
data class WorkoutSet(
    val id: String,
    /** One for each [Part] of the Exercise, in the same order. */
    val values: List<PartValues>,
    val performed: Boolean = false
) {
    /** Whether every required value is there. The weight is optional. */
    val canBePerformed: Boolean get() = values.all { it.reps != null }
}

/** What was done of one [Part]. A value is null while its field is empty. */
data class PartValues(
    /** In hundredths of the [unit], so that `7.5` is exactly 750. */
    val weight: Int? = null,
    /** Also known while the [weight] is empty. Null when the Part has no weight. */
    val unit: WeightUnit? = null,
    val reps: Int? = null,
    /**
     * What the [weight] was before its unit was switched, in hundredths of the other unit. Null when the user has
     * typed the [weight].
     */
    val originalWeight: Int? = null
)

/** The entry to open when the app starts: the first one with a Set that is not performed, or else the last one. */
fun Workout.entryToContinue(): WorkoutEntry? =
    entries.find { entry -> entry.sets.any { !it.performed } } ?: entries.lastOrNull()

/** Adds [exercise] at the end, with one empty Set in the Default Unit. */
fun Workout.add(exercise: Exercise): Workout {
    val empty = WorkoutSet(newId(), exercise.parts.map { PartValues(unit = it.defaultUnit) })
    return copy(entries = entries + WorkoutEntry(newId(), exercise.id, listOf(empty)))
}

/** Adds a Set to the entry, with the values of the one above. It is not performed yet. */
fun Workout.addSet(entryId: String): Workout = copy(
    entries = entries.map { entry ->
        if (entry.id == entryId) {
            entry.copy(sets = entry.sets + entry.sets.last().copy(id = newId(), performed = false))
        } else {
            entry
        }
    }
)

/** Ticks the Set or removes its tick. Without its required values it cannot be ticked, and nothing changes. */
fun Workout.setPerformed(setId: String, performed: Boolean): Workout = changeSet(setId) {
    if (performed && !it.canBePerformed) it else it.copy(performed = performed)
}

/** Enters the weight of a Set, in hundredths. Null empties it. */
fun Workout.changeWeight(setId: String, weight: Int?): Workout =
    changeValues(setId) { it.copy(weight = weight, originalWeight = null) }

/** Enters the reps of a Set. Null empties them. */
fun Workout.changeReps(setId: String, reps: Int?): Workout =
    changeValues(setId) { it.copy(reps = reps) }

/**
 * Changes the values of a Set, also of a performed one. That one always has its required values: a change that empties
 * one is only half of a new number, so the old one stays.
 */
private fun Workout.changeValues(setId: String, change: (PartValues) -> PartValues): Workout =
    changeSet(setId) {
        val changed = it.copy(values = it.values.map(change))
        if (changed.performed && !changed.canBePerformed) it else changed
    }

private fun Workout.changeSet(id: String, change: (WorkoutSet) -> WorkoutSet) = copy(
    entries = entries.map { entry ->
        entry.copy(sets = entry.sets.map { if (it.id == id) change(it) else it })
    }
)

private fun newId() = UUID.randomUUID().toString()
