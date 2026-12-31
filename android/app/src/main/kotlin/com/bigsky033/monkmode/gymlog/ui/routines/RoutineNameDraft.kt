package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.gymlog.domain.isName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class RoutineNameState(
    val text: String,
    /** The ID of the Routine that has the name now. */
    val savedAs: String? = null
) {
    val canSave get() = isName(text) && savedAs == null
}

/**
 * The name that the user types for a Routine. Nothing changes until they save it. The text is also in [saved], so that it
 * is still there after Android has ended the app.
 */
class RoutineNameDraft(private val saved: SavedStateHandle) {
    private val mutableState =
        MutableStateFlow(saved.get<String>(KEY)?.let { RoutineNameState(it) })

    /** Null while the user types none. */
    val state: StateFlow<RoutineNameState?> = mutableState.asStateFlow()

    fun start(name: String = "") = change(name)

    fun change(text: String) {
        saved[KEY] = text
        mutableState.value = RoutineNameState(text)
    }

    fun markSaved(routineId: String) {
        saved[KEY] = null
        mutableState.update { it?.copy(savedAs = routineId) }
    }

    fun close() {
        saved[KEY] = null
        mutableState.value = null
    }
}

private const val KEY = "routineName"
