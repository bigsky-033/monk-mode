package com.bigsky033.monkmode.gymlog.domain

/**
 * Adds the entries of the [routine] below the others, also when one of the Exercises is already there. So a finished Workout
 * is in progress again, unless there is nothing to add. The [exercises] are those of the [routine]. An entry without its Exercise there is left out.
 * [fillIn] says what [earlier] is.
 */
fun Workout.add(
    routine: Routine,
    exercises: List<Exercise>,
    earlier: List<WorkoutEntry> = emptyList()
): Workout {
    val byId = exercises.associateBy { it.id }
    val added = routine.entries.mapNotNull { entry ->
        byId[entry.exerciseId]?.let {
            newEntry(it, earlier, routine.id, entry.targetSets)
                .copy(targetReps = entry.targetReps, routineNote = entry.note)
        }
    }
    return copy(entries = entries + added, finished = finished && added.isEmpty())
}
