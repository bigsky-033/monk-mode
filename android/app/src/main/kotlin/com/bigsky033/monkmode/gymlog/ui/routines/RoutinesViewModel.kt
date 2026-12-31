package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.duplicate
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class RoutinesViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val routines: RoutineStore
) : ViewModel() {
    /** Null while the database is read. */
    val state: StateFlow<List<Routine>?> = routines.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The name of a new Routine. */
    val newName = RoutineNameDraft(saved)

    private var creating: Job? = null

    /** Does nothing on a second quick tap. When it could not be saved, the user still has the name, and can try again. */
    fun create() {
        val name = newName.state.value?.takeIf { it.canSave } ?: return
        if (creating?.isActive == true) return
        val routine = newRoutine(name.text)
        creating = run { routines.add(routine).onSuccess { newName.markSaved(routine.id) } }
    }

    /** Puts a copy with this [name] right below the [routine]. */
    fun copy(routine: Routine, name: String) {
        run { routines.add(routine.duplicate(name), below = routine.id) }
    }

    fun moveUp(id: String) {
        run { routines.move(id, places = -1) }
    }

    fun moveDown(id: String) {
        run { routines.move(id, places = 1) }
    }

    fun delete(id: String) {
        run { routines.delete(id) }
    }

    /** When it has worked, a change to a Routine that could not be saved before may work now, too. */
    private fun run(change: suspend () -> Result<Unit>): Job =
        // Undispatched, so that it is in the queue before the app does anything else, even if the scope has just ended
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            change().onSuccess { routines.saveUnsaved() }
        }
}
