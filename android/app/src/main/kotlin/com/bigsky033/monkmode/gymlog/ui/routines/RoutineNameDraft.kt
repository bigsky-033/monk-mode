package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.gymlog.domain.isName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class RoutineNameState(
    val text: String,
    /** From Save until the answer of the database. */
    val isSaving: Boolean = false,
    /** The ID of the Routine that has the name now. */
    val savedAs: String? = null
) {
    /** Not from Save on, so that the Routine gets the name that is on screen. Again when it could not be saved. */
    val canChange get() = !isSaving && savedAs == null

    val canSave get() = isName(text) && canChange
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

    fun start(name: String = "") {
        saved[KEY] = name
        mutableState.value = RoutineNameState(name)
    }

    /** Does nothing while the name cannot change. */
    fun change(text: String) {
        if (state.value?.canChange != false) start(text)
    }

    /**
     * The name that the user wants to save now. Null when there is none, and also on a second quick tap. [markSaved] or
     * [markNotSaved] has to follow.
     */
    fun startSaving(): String? {
        val state = state.value?.takeIf { it.canSave } ?: return null
        mutableState.value = state.copy(isSaving = true)
        return state.text
    }

    fun markSaved(routineId: String) {
        saved[KEY] = null
        mutableState.update { it?.copy(isSaving = false, savedAs = routineId) }
    }

    /** The user still has the name, and can try again. */
    fun markNotSaved() = mutableState.update { it?.copy(isSaving = false) }

    fun close() {
        saved[KEY] = null
        mutableState.value = null
    }
}

private const val KEY = "routineName"
