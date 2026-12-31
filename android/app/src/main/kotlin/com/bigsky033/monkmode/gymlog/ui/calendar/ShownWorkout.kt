package com.bigsky033.monkmode.gymlog.ui.calendar

import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.ui.Shown
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/** The Workout of [date] while it is on screen, or that there is none. */
class ShownWorkout(val date: LocalDate, private val workouts: WorkoutStore, scope: CoroutineScope) :
    Shown<Workout>(scope) {
    val workout: StateFlow<Workout?> get() = content

    override suspend fun edit(change: (Workout?) -> Workout?) = workouts.edit(date, change)

    override fun observe() = workouts.observe(date)

    override fun setUnsaved(content: Workout?) = workouts.setUnsaved(content)

    override fun observeDeletedExercises() = workouts.observeDeletedExercises()

    override fun withoutDeletedExercises(content: Workout) =
        workouts.withoutDeletedExercises(content)
}
