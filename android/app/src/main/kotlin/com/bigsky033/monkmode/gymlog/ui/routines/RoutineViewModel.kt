package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeNoteOfEntry
import com.bigsky033.monkmode.gymlog.domain.changeTargetReps
import com.bigsky033.monkmode.gymlog.domain.changeTargetSets
import com.bigsky033.monkmode.gymlog.domain.moveDown
import com.bigsky033.monkmode.gymlog.domain.moveUp
import com.bigsky033.monkmode.gymlog.domain.removeEntry
import com.bigsky033.monkmode.gymlog.domain.rename
import com.bigsky033.monkmode.gymlog.ui.Message
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface RoutineState {
    /** While the database is read. */
    data object Loading : RoutineState

    data class Shown(val name: String, val entries: List<RoutineEntryState>) : RoutineState

    /** There is no such Routine any more. */
    data object Deleted : RoutineState
}

data class RoutineEntryState(val entry: RoutineEntry, val exercise: Exercise)

@HiltViewModel(assistedFactory = RoutineViewModel.Factory::class)
class RoutineViewModel @AssistedInject constructor(
    @Assisted private val id: String,
    saved: SavedStateHandle,
    routines: RoutineStore,
    catalog: CatalogStore
) : ViewModel() {
    private val shown = ShownRoutine(id, routines, viewModelScope)

    init {
        // What could not be saved is still here when the user comes back, and is saved now
        routines.findUnsaved(id)?.let(shown::replace)
        viewModelScope.launch { shown.follow() }
    }

    val state: StateFlow<RoutineState> = combine(
        shown.routine,
        routines.observe(id),
        catalog.observeAll()
    ) { routine, saved, exercises ->
        when {
            routine != null -> RoutineState.Shown(routine.name, entries(routine, exercises))
            saved == null -> RoutineState.Deleted
            else -> RoutineState.Loading
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RoutineState.Loading)

    private fun entries(routine: Routine, exercises: List<Exercise>): List<RoutineEntryState> {
        val byId = exercises.associateBy { it.id }
        // A new Exercise can be in the Routine a moment before the catalog has brought it
        return routine.entries.mapNotNull { entry ->
            byId[entry.exerciseId]?.let { RoutineEntryState(entry, it) }
        }
    }

    private val mutableMessage = MutableStateFlow<Message?>(null)

    /** Apart from [state], because it comes and goes by itself. */
    val message: StateFlow<Message?> = mutableMessage.asStateFlow()

    /** Another name for the Routine. */
    val newName = RoutineNameDraft(saved)

    fun startRenaming() {
        shown.routine.value?.let { newName.start(it.name) }
    }

    fun rename() {
        val name = newName.state.value?.takeIf { it.canSave } ?: return
        change { it.rename(name.text) }
        newName.markSaved(id)
    }

    fun add(exercise: Exercise) = change { it.add(exercise) }

    /** Without a number, the Target does not say how many Sets. */
    fun changeTargetSets(entryId: String, text: String) =
        change { it.changeTargetSets(entryId, text.toIntOrNull()) }

    fun changeTargetReps(entryId: String, text: String) =
        change { it.changeTargetReps(entryId, text) }

    fun changeNote(entryId: String, note: String) = change { it.changeNoteOfEntry(entryId, note) }

    fun moveUp(entryId: String) = change { it.moveUp(entryId) }

    fun moveDown(entryId: String) = change { it.moveDown(entryId) }

    fun removeEntry(entryId: String) {
        val before = shown.routine.value ?: return
        change { it.removeEntry(entryId) }
        if (shown.routine.value != before) {
            val undo = { shown.replace(before) }
            mutableMessage.value = Message(R.string.routine_entry_removed, undo)
        }
    }

    fun undo(message: Message) {
        // The second of two quick taps finds nothing, and neither does one that comes after a change
        if (mutableMessage.value != message) return
        message.undo?.invoke()
        closeMessage(message)
    }

    fun closeMessage(message: Message) {
        if (mutableMessage.value == message) mutableMessage.value = null
    }

    /**
     * The user goes to another screen or app. It tries again to save what could not be saved before. Undo ends here,
     * because on another screen, where an Exercise can be merged, nothing knows that it could bring that one back.
     */
    fun leave() {
        mutableMessage.value = null
        // Undispatched, so that it is in the queue before the app does anything else
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) { shown.save() }
    }

    private fun change(change: (Routine) -> Routine) {
        val before = shown.routine.value
        // Its Undo would take away this change, too
        if (shown.change(change) != before) mutableMessage.value = null
    }

    @AssistedFactory
    interface Factory {
        fun create(id: String): RoutineViewModel
    }
}
