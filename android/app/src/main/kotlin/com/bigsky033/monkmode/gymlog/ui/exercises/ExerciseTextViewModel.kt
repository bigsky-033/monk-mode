package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.SaveResult
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.addAlias
import com.bigsky033.monkmode.gymlog.domain.isName
import com.bigsky033.monkmode.gymlog.domain.rename
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the user can type for an Exercise and then save with a button. */
enum class ExerciseText { Name, Alias }

data class ExerciseTextState(
    val text: String,
    /** The Exercise that has the name already, known after trying to save it. */
    val nameTakenBy: Exercise? = null,
    val isSaved: Boolean = false
) {
    val canSave get() = isName(text)
}

/** The text is also in [saved], so that it is still there after Android has ended the app. */
@HiltViewModel(assistedFactory = ExerciseTextViewModel.Factory::class)
class ExerciseTextViewModel @AssistedInject constructor(
    @Assisted private val exercise: Exercise,
    @Assisted private val kind: ExerciseText,
    private val saved: SavedStateHandle,
    private val catalog: CatalogStore
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        ExerciseTextState(
            saved["text"] ?: when (kind) {
                ExerciseText.Name -> exercise.name
                ExerciseText.Alias -> ""
            }
        )
    )
    val state: StateFlow<ExerciseTextState> = mutableState.asStateFlow()

    fun change(text: String) {
        saved["text"] = text
        mutableState.update { it.copy(text = text, nameTakenBy = null) }
    }

    private var saving: Job? = null

    /** Does nothing on a second quick tap. */
    fun save() {
        val text = state.value.text
        if (!state.value.canSave || state.value.isSaved || saving?.isActive == true) return
        saving = viewModelScope.launch {
            catalog.edit(exercise.id) {
                when (kind) {
                    ExerciseText.Name -> it.rename(text)
                    ExerciseText.Alias -> it.addAlias(text)
                }
            }.onSuccess { result ->
                mutableState.update {
                    when (result) {
                        SaveResult.Saved -> it.copy(isSaved = true)
                        is SaveResult.NameTaken -> it.copy(nameTakenBy = result.by)
                    }
                }
            }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(exercise: Exercise, kind: ExerciseText): ExerciseTextViewModel
    }
}
