package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.MergeResult
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.ExerciseUse
import com.bigsky033.monkmode.gymlog.domain.ValueColumn
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.addTag
import com.bigsky033.monkmode.gymlog.domain.changeDefaultUnit
import com.bigsky033.monkmode.gymlog.domain.changeType
import com.bigsky033.monkmode.gymlog.domain.removeTag
import com.bigsky033.monkmode.gymlog.domain.sortedTags
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ExerciseState {
    /** While the catalog is read. */
    data object Loading : ExerciseState

    data class Shown(
        val exercise: Exercise,
        /** The Tags to choose from. */
        val tags: List<String>,
        /** What the user has typed, also when it could not be saved. */
        val fixedNote: String,
        /** Then its type is almost fixed. */
        val isInWorkout: Boolean,
        val isInRoutine: Boolean
    ) : ExerciseState {
        /** Then more goes when it is deleted, and so it can also be hidden. */
        val isUsed get() = isInWorkout || isInRoutine

        /** The Exercise Types to choose from. Empty when the type is fixed, as it always is in a Superset. */
        val types: List<ExerciseType>
            get() {
                val type = exercise.parts.singleOrNull()?.type ?: return emptyList()
                return ExerciseType.entries.filter { !isInWorkout || type.canBecome(it) }
                    .takeIf { it.size > 1 }.orEmpty()
            }
    }

    /** The user has merged the Exercise into the one with the ID [into]. */
    data class Merged(val into: String) : ExerciseState

    /** There is no such Exercise any more. */
    data object Deleted : ExerciseState
}

@HiltViewModel(assistedFactory = ExerciseViewModel.Factory::class)
class ExerciseViewModel @AssistedInject constructor(
    @Assisted private val id: String,
    private val saved: SavedStateHandle,
    private val catalog: CatalogStore
) : ViewModel() {
    /** Null until the user changes it. After that, it is the newest one, because nothing else changes it meanwhile. */
    private val typedNote = saved.getMutableStateFlow<String?>("fixedNote", null)

    /** The ID of the other Exercise from the moment the user merges them. Null again when they were not merged. */
    private val mergingInto = MutableStateFlow<String?>(null)

    private val mutableRefusal = MutableStateFlow<MergeResult.Refused?>(null)

    /** Why the Exercise was not merged, until the user knows of it. */
    val refusal: StateFlow<MergeResult.Refused?> = mutableRefusal.asStateFlow()

    /** A Tag stays here when no Exercise has it any more. So one that was taken away by mistake can be tapped again. */
    private var tags = emptyList<String>()

    val state: StateFlow<ExerciseState> =
        combine(
            catalog.observeAll(),
            catalog.observeIsInWorkout(id),
            catalog.observeIsInRoutine(id),
            typedNote,
            mergingInto
        ) { exercises, isInWorkout, isInRoutine, note, into ->
            tags = (tags + exercises.flatMap { it.tags }).sortedTags()
            exercises.find { it.id == id }?.let {
                ExerciseState.Shown(it, tags, note ?: it.fixedNote, isInWorkout, isInRoutine)
            } ?: into?.let(ExerciseState::Merged) ?: ExerciseState.Deleted
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExerciseState.Loading)

    fun removeAlias(alias: String) = edit { it.copy(aliases = it.aliases - alias) }

    fun setTag(tag: String, isOn: Boolean) =
        edit { if (isOn) it.addTag(tag) else it.removeTag(tag) }

    /** Without a [unit], a weight gets the last one, also when there was a type without a weight in between. */
    fun changeType(type: ExerciseType, unit: WeightUnit = lastUnit()) {
        saved["unit"] = unit
        edit { it.changeType(type, unit) }
    }

    private fun lastUnit(): WeightUnit {
        val shown = state.value as? ExerciseState.Shown
        return saved["unit"] ?: shown?.exercise?.parts?.singleOrNull()?.defaultUnit ?: WeightUnit.Kg
    }

    fun changeUnit(column: ValueColumn, unit: WeightUnit) {
        saved["unit"] = unit
        edit { it.changeDefaultUnit(column, unit) }
    }

    /** Saves every change of the text at once. */
    fun changeFixedNote(text: String) {
        typedNote.value = text
        edit { it.copy(fixedNote = text) }
    }

    /** The last chance to save a text that could not be saved before. */
    fun leave() {
        val text = typedNote.value
        if (text != null && state.value is ExerciseState.Shown) edit { it.copy(fixedNote = text) }
    }

    fun setHidden(hidden: Boolean) = edit { it.copy(hidden = hidden) }

    private val isAskingToDelete = saved.getMutableStateFlow("isAskingToDelete", false)

    /** What goes with the Exercise, for the question before it is deleted. Null while the user is not asked. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val useToDelete: StateFlow<ExerciseUse?> = isAskingToDelete
        .flatMapLatest { isAsking -> if (isAsking) catalog.observeUse(id) else flowOf(null) }
        // With thousands of Sets, it would hold up the screen
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun askToDelete() {
        isAskingToDelete.value = true
    }

    fun stopAskingToDelete() {
        isAskingToDelete.value = false
    }

    /** From the moment the user deletes the Exercise. False again when it was not deleted. */
    private var isDeleting = false

    /**
     * Deletes the Exercise with everything that the user has [confirmed]. When something else would go by now, nothing
     * happens, and the question stays with the new numbers.
     */
    fun delete(confirmed: ExerciseUse) {
        if (isDeleting || mergingInto.value != null) return
        isDeleting = true
        // Undispatched for the same reason as in edit()
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val isGone = catalog.delete(id, confirmed).getOrNull()
            isDeleting = isGone == true
            if (isGone != false) stopAskingToDelete()
        }
    }

    /** Merges the Exercise into the one with the ID [into]. The second of two quick taps does nothing. */
    fun merge(into: String) {
        if (isDeleting || mergingInto.value != null) return
        mergingInto.value = into
        // The page shows it, also when it could not be saved. So it has to move to the other one, too.
        val note = typedNote.value
        // Undispatched for the same reason as in edit()
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = catalog.merge(from = id, into) {
                it.copy(fixedNote = note ?: it.fixedNote)
            }
                .getOrNull()
            if (result != MergeResult.Merged) {
                mergingInto.value = null
                mutableRefusal.value = result as? MergeResult.Refused
            }
        }
    }

    fun closeRefusal() {
        mutableRefusal.value = null
    }

    private fun edit(change: (Exercise) -> Exercise) {
        // The Exercise may be gone by the time this is saved
        if (isDeleting || mergingInto.value != null) return
        // Undispatched, so that it is in the queue before the app does anything else, even if the scope has just ended
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) { catalog.edit(id, change) }
    }

    @AssistedFactory
    interface Factory {
        fun create(id: String): ExerciseViewModel
    }
}
