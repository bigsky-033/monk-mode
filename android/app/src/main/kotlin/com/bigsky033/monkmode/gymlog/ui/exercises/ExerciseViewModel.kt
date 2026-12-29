package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.addTag
import com.bigsky033.monkmode.gymlog.domain.changeDefaultUnit
import com.bigsky033.monkmode.gymlog.domain.removeTag
import com.bigsky033.monkmode.gymlog.domain.sortedTags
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

    data class Shown(
        val exercise: Exercise,
        /** The Tags to choose from. */
        val tags: List<String>
    ) : ExerciseState

    /** There is no such Exercise any more. */
    data object Deleted : ExerciseState
}

@HiltViewModel(assistedFactory = ExerciseViewModel.Factory::class)
class ExerciseViewModel @AssistedInject constructor(
    @Assisted private val id: String,
    private val catalog: CatalogStore
) : ViewModel() {
    /** A Tag stays here when no Exercise has it any more. So one that was taken away by mistake can be tapped again. */
    private var tags = emptyList<String>()

    val state: StateFlow<ExerciseState> = catalog.observeAll()
        .map { exercises ->
            tags = (tags + exercises.flatMap { it.tags }).sortedTags()
            exercises.find { it.id == id }?.let { ExerciseState.Shown(it, tags) }
                ?: ExerciseState.Deleted
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExerciseState.Loading)

    fun removeAlias(alias: String) = edit { it.copy(aliases = it.aliases - alias) }

    fun setTag(tag: String, isOn: Boolean) =
        edit { if (isOn) it.addTag(tag) else it.removeTag(tag) }

    fun changeUnit(unit: WeightUnit) = edit { it.changeDefaultUnit(unit) }

    private fun edit(change: (Exercise) -> Exercise) {
        viewModelScope.launch { catalog.edit(id, change) }
    }

    @AssistedFactory
    interface Factory {
        fun create(id: String): ExerciseViewModel
    }
}
