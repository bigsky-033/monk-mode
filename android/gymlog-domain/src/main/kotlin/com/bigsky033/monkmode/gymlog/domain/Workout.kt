package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import java.util.UUID

/** Everything trained on one calendar date. The date identifies it. */
data class Workout(
    val date: LocalDate,
    val entries: List<WorkoutEntry> = emptyList(),
    /** Whether it is over. It then has only performed Sets. */
    val finished: Boolean = false,
    /** About the whole day. Empty when there is none, like the notes below. */
    val note: String = ""
)

/** One [Exercise] as it appears in one [Workout]. It has at least one Set. */
data class WorkoutEntry(
    val id: String,
    val exerciseId: String,
    val sets: List<WorkoutSet>,
    /** About this day. The Fixed Note belongs to the Exercise instead. */
    val note: String = "",
    /** The [Routine] that it came from. Null when there was none, or when that one is deleted. */
    val routineId: String? = null,
    /**
     * The Target, and below it the note, that the [RoutineEntry] had when it was added. So a later change to the Routine
     * changes nothing here.
     */
    val targetSets: Int? = null,
    val targetReps: String = "",
    val routineNote: String = ""
)

/** One effort within a [WorkoutEntry]. Only a [performed] one counts as training done. */
data class WorkoutSet(
    val id: String,
    /** One for each [Part] of the Exercise, in the same order. */
    val values: List<PartValues>,
    val performed: Boolean = false,
    /** Whether it was only preparation. */
    val warmUp: Boolean = false,
    /** The variation that was performed. Empty when there is nothing to say. */
    val label: String = "",
    val note: String = ""
)

/** What was done of one [Part]. A value is null while its field is empty. */
data class PartValues(
    /** In hundredths of the [unit], so that `7.5` is exactly 750. */
    val weight: Int? = null,
    /** Also known while the [weight] is empty. Null when the Part has no weight. */
    val unit: WeightUnit? = null,
    val reps: Int? = null,
    /** Also for a type that is measured in minutes. */
    val seconds: Int? = null,
    /** In hundredths of a km/h. */
    val speed: Int? = null,
    /** In hundredths of a percent. */
    val incline: Int? = null,
    /**
     * What the [weight] was before its unit was switched, in hundredths of the other unit. Null when the user has
     * typed the [weight]. It is only there to switch back while the Workout is in progress. So no finished Workout, new
     * entry or Backup gets it, and no history or Table Export shows it.
     */
    val originalWeight: Int? = null
) {
    operator fun get(type: ValueType): Int? = when (type) {
        ValueType.Weight -> weight
        ValueType.Reps -> reps
        ValueType.Seconds, ValueType.Minutes -> seconds
        ValueType.Speed -> speed
        ValueType.Incline -> incline
    }

    /** Null empties the value. */
    internal fun change(type: ValueType, number: Int?): PartValues = when (type) {
        ValueType.Weight -> copy(weight = number, originalWeight = null)
        ValueType.Reps -> copy(reps = number)
        ValueType.Seconds, ValueType.Minutes -> copy(seconds = number)
        ValueType.Speed -> copy(speed = number)
        ValueType.Incline -> copy(incline = number)
    }
}

/** The entry to open when the app starts: the first one with a Set that is not performed, or else the last one. */
fun Workout.entryToContinue(): WorkoutEntry? =
    entries.find { entry -> entry.sets.any { !it.performed } } ?: entries.lastOrNull()

/** Adds [exercise] at the end. [fillIn] says what [earlier] is. So a finished Workout is in progress again. */
fun Workout.add(exercise: Exercise, earlier: List<WorkoutEntry> = emptyList()): Workout =
    copy(entries = entries + newEntry(exercise, earlier), finished = false)

/** An entry with the Sets that [fillIn] makes. */
internal fun newEntry(
    exercise: Exercise,
    earlier: List<WorkoutEntry>,
    routineId: String? = null,
    targetSets: Int? = null
) = WorkoutEntry(
    id = newId(),
    exerciseId = exercise.id,
    sets = fillIn(exercise, routineId, targetSets, earlier),
    routineId = routineId,
    targetSets = targetSets
)

/** Adds a Set to the entry, with the values and the label of the one above. It is not performed yet, and no Warm-up Set. */
fun Workout.addSet(entryId: String): Workout = copy(
    entries = entries.map { entry ->
        if (entry.id == entryId) {
            entry.copy(sets = entry.sets + entry.sets.last().toDoAgain().copy(warmUp = false))
        } else {
            entry
        }
    }
)

/** A new Set with everything but the tick and the note, which are only about the old one. */
internal fun WorkoutSet.toDoAgain() = copy(id = newId(), performed = false, note = "")

/** Ticks the Set of an entry with [exercise]. Without its required values it cannot be ticked, and nothing changes. */
fun Workout.tick(setId: String, exercise: Exercise): Workout = changeSet(setId) {
    if (it.hasRequiredValues(exercise.parts)) it.copy(performed = true) else it
}

internal fun WorkoutSet.hasRequiredValues(parts: List<Part>) =
    parts.zip(values).all { (part, values) ->
        part.type.values.all { !it.isRequired || values[it] != null }
    }

/** Removes the tick of the Set. */
fun Workout.untick(setId: String): Workout = changeSet(setId) { it.copy(performed = false) }

/**
 * Enters a value of a Set, also of a performed one. Null empties it.
 *
 * A performed Set always has its required values. Emptying one is only half of a new number, so the old one stays.
 */
fun Workout.changeValue(setId: String, column: ValueColumn, number: Int?): Workout =
    changeSet(setId) { set ->
        if (set.performed && column.type.isRequired && number == null) {
            set
        } else {
            set.change(column) { it.change(column.type, number) }
        }
    }

internal fun Workout.changeSet(id: String, change: (WorkoutSet) -> WorkoutSet) = copy(
    entries = entries.map { entry ->
        entry.copy(sets = entry.sets.map { if (it.id == id) change(it) else it })
    }
)

internal fun newId() = UUID.randomUUID().toString()
