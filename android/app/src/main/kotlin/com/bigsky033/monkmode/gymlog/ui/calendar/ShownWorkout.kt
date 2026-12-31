package com.bigsky033.monkmode.gymlog.ui.calendar

import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.domain.Workout
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The Workout of [date] while it is on screen, or that there is none. A change shows at once, and is saved right
 * behind. So the next change always starts from what the user sees, however long the database takes.
 *
 * Each save writes the Workout as it is on screen. So a change that could not be saved is saved with the next one, also
 * when that one changes nothing.
 *
 * For the main thread only.
 */
class ShownWorkout(
    val date: LocalDate,
    private val workouts: WorkoutStore,
    private val scope: CoroutineScope
) {
    private val mutableWorkout = MutableStateFlow<Workout?>(null)

    /** Null while there is none. */
    val workout: StateFlow<Workout?> = mutableWorkout.asStateFlow()

    /** The number of the last change, and of the last one that is saved. A save covers all changes before it. */
    private var lastChange = 0
    private var lastSaved = 0

    /** Whether what is saved may have to be shown, because the last load() could not do it. */
    private var isLoadDue = false

    /** Returns the Workout as it is on screen now. Null when there is none, and so nothing to change. */
    fun change(change: (Workout) -> Workout): Workout? {
        val before = workout.value ?: return null
        return change(before).also(::replace)
    }

    /** Shows and saves [after] instead of what is on screen. Null deletes the Workout, and an earlier one brings it back. */
    fun replace(after: Workout?) {
        if (after != workout.value) {
            mutableWorkout.value = after
            lastChange++
            tellIfUnsaved()
        }
        // Undispatched, so that it is in the queue before the app does anything else, even if the scope has just ended
        scope.launch(start = CoroutineStart.UNDISPATCHED) { save() }
    }

    /** Saves what is on screen, unless that has happened already. Returns whether everything is saved now. */
    suspend fun save(): Boolean {
        if (lastSaved < lastChange) {
            val number = lastChange
            val shown = workout.value
            workouts.edit(date) { shown }.onSuccess { lastSaved = maxOf(lastSaved, number) }
            tellIfUnsaved()
            // The answer to load() can be here before the one to this save, and is of no use then
            if (isLoadDue && lastSaved == lastChange) load()
        }
        return lastSaved == lastChange
    }

    private fun tellIfUnsaved() =
        workouts.setUnsaved(workout.value.takeIf { lastSaved < lastChange })

    /**
     * Reads what is saved. What is on screen stays when it is newer, or when it could not be saved. Then the next save
     * that succeeds reads it again.
     */
    suspend fun load() {
        val lastChangeBefore = lastChange
        isLoadDue = true
        // Not a change, but it waits for its turn behind all changes so far
        workouts.edit(date) { it }.onSuccess { saved ->
            if (lastChange == lastChangeBefore && lastSaved == lastChange) {
                mutableWorkout.value = saved
                isLoadDue = false
            }
        }
    }

    /** Shows also what others change. It never ends by itself. */
    suspend fun follow() = workouts.observe(date).collect { saved ->
        // This can be older than the last change here. If so, load() waits for that one.
        if (saved != workout.value) load()
    }
}
