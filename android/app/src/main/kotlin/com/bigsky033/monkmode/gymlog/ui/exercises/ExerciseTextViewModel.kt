package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.SaveResult
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.addAlias
import com.bigsky033.monkmode.gymlog.domain.addTag
import com.bigsky033.monkmode.gymlog.domain.isName
import com.bigsky033.monkmode.gymlog.domain.isSameTag
import com.bigsky033.monkmode.gymlog.domain.rename
import com.bigsky033.monkmode.gymlog.domain.sortedTags
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the user can type for an Exercise and then save with a button. */
enum class ExerciseText { Name, Alias, Tag }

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
                ExerciseText.Alias, ExerciseText.Tag -> ""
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
            save(text).onSuccess { result ->
                mutableState.update {
                    when (result) {
                        SaveResult.Saved -> it.copy(isSaved = true)
                        is SaveResult.NameTaken -> it.copy(nameTakenBy = result.by)
                    }
                }
            }
        }
    }

    /** Shows the hidden Exercise that has the name. It keeps the name, so the user still needs another one here. */
    fun showAgain() {
        val hidden = state.value.nameTakenBy ?: return
        viewModelScope.launch {
            catalog.edit(hidden.id) { it.copy(hidden = false) }.onSuccess {
                mutableState.update {
                    it.copy(nameTakenBy = it.nameTakenBy?.copy(hidden = false))
                }
            }
        }
    }

    private suspend fun save(text: String) = when (kind) {
        ExerciseText.Name -> catalog.edit(exercise.id) { it.rename(text) }

        ExerciseText.Alias -> catalog.edit(exercise.id) { it.addAlias(text) }

        ExerciseText.Tag -> {
            // If the catalog has the Tag, it keeps that spelling
            val tags = catalog.observeAll().first().flatMap { it.tags }.sortedTags()
            val tag = tags.find { isSameTag(it, text) } ?: text
            catalog.edit(exercise.id) { it.addTag(tag) }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(exercise: Exercise, kind: ExerciseText): ExerciseTextViewModel
    }
}
