package com.bigsky033.monkmode.gymlog.ui.calendar

import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.ui.Shown
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive

/** The Workout of [date] while it is on screen, or that there is none. */
class ShownWorkout(
    val date: LocalDate,
    private val workouts: WorkoutStore,
    private val scope: CoroutineScope
) : Shown<Workout>(scope) {
    val workout: StateFlow<Workout?> get() = content

    override suspend fun edit(change: (Workout?) -> Workout?) = workouts.edit(date, change)

    override fun observe() = workouts.observe(date)

    /** A change right after the end of the screen is still written, but nobody would hear whether it is saved. */
    override fun setUnsaved(content: Workout?) =
        workouts.setUnsaved(content.takeIf { scope.isActive }, screen = this)

    override fun observeDeletedExercises() = workouts.observeDeletedExercises()

    override fun withoutDeletedExercises(content: Workout) =
        workouts.withoutDeletedExercises(content)
}
