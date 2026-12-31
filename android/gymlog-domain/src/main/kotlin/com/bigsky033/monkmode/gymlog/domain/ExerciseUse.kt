package com.bigsky033.monkmode.gymlog.domain

/** What is deleted together with an Exercise. */
data class ExerciseUse(
    /** How many Workouts have it. */
    val workouts: Int = 0,
    /** All its Sets there, also those that are not performed. */
    val sets: Int = 0,
    /** How many of the [workouts] are deleted completely, as [withoutExercises] says. */
    val lostWorkouts: Int = 0,
    /** How many Routines have it. */
    val routines: Int = 0
)

/**
 * How much of these [workouts] and [routines] is deleted together with the Exercise with this [id].
 *
 * While a change could not be saved, there are two versions of a Workout or a Routine, and both can be in the list, the
 * one on screen last. Then everything counts that is in either of them. So never more is gone than this says.
 */
fun useOfExercise(id: String, workouts: List<Workout>, routines: List<Routine>): ExerciseUse {
    val ids = setOf(id)
    val sets = workouts.flatMap { it.entries }.filter { it.exerciseId == id }.flatMap { it.sets }
    return ExerciseUse(
        workouts = workouts.filter { it.withoutExercises(ids) != it }.distinctBy { it.date }.size,
        sets = sets.distinctBy { it.id }.size,
        // The one on screen is what stays
        lostWorkouts = workouts.associateBy { it.date }.values
            .count { it.withoutExercises(ids) == null },
        routines = routines.filter { it.withoutExercises(ids) != it }.distinctBy { it.id }.size
    )
}
