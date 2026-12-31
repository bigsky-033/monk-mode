package com.bigsky033.monkmode.gymlog.ui.routines

import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.ui.Shown
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/** The Routine with this [id] while it is on screen. It is never deleted here. */
class ShownRoutine(
    private val id: String,
    private val routines: RoutineStore,
    scope: CoroutineScope
) : Shown<Routine>(scope) {
    val routine: StateFlow<Routine?> get() = content

    override suspend fun edit(change: (Routine?) -> Routine?) =
        routines.edit(id) { change(it) ?: it }

    override fun observe() = routines.observe(id)

    /** The store itself knows when it is saved. */
    override fun setUnsaved(content: Routine?) {
        if (content != null) routines.setUnsaved(content)
    }

    override fun observeDeletedExercises() = routines.observeDeletedExercises()

    override fun withoutDeletedExercises(content: Routine) =
        routines.withoutDeletedExercises(content)
}
