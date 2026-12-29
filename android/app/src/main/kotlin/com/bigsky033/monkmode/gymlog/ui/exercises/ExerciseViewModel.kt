package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.domain.Exercise
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ExerciseState {
    /** While the catalog is read. */
    data object Loading : ExerciseState

    data class Shown(val exercise: Exercise) : ExerciseState

    /** There is no such Exercise any more. */
    data object Deleted : ExerciseState
}

@HiltViewModel(assistedFactory = ExerciseViewModel.Factory::class)
class ExerciseViewModel @AssistedInject constructor(
    @Assisted private val id: String,
    private val catalog: CatalogStore
) : ViewModel() {
    val state: StateFlow<ExerciseState> = catalog.observeAll()
        .map { exercises ->
            exercises.find { it.id == id }?.let { ExerciseState.Shown(it) } ?: ExerciseState.Deleted
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExerciseState.Loading)

    fun removeAlias(alias: String) = edit { it.copy(aliases = it.aliases - alias) }

    private fun edit(change: (Exercise) -> Exercise) {
        viewModelScope.launch { catalog.edit(id, change) }
    }

    @AssistedFactory
    interface Factory {
        fun create(id: String): ExerciseViewModel
    }
}
