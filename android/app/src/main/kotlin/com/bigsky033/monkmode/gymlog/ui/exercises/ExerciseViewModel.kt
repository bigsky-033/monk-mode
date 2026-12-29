package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ExerciseState {
    /** While the catalog is read. */
    data object Loading : ExerciseState

    data class Shown(
        val exercise: Exercise,
        /** The Tags to choose from. */
        val tags: List<String>,
        val isUsed: Boolean
    ) : ExerciseState {
        /** The Exercise Types to choose from. Empty when the type is fixed. */
        val types: List<ExerciseType>
            get() {
                // The Parts of a Superset come with #14
                val type = exercise.parts.singleOrNull()?.type ?: return emptyList()
                return ExerciseType.entries.filter { !isUsed || type.canBecome(it) }
                    .takeIf { it.size > 1 }.orEmpty()
            }
    }

    /** There is no such Exercise any more. */
    data object Deleted : ExerciseState
}

@HiltViewModel(assistedFactory = ExerciseViewModel.Factory::class)
class ExerciseViewModel @AssistedInject constructor(
    @Assisted private val id: String,
    private val saved: SavedStateHandle,
    private val catalog: CatalogStore
) : ViewModel() {
    /** A Tag stays here when no Exercise has it any more. So one that was taken away by mistake can be tapped again. */
    private var tags = emptyList<String>()

    val state: StateFlow<ExerciseState> =
        combine(catalog.observeAll(), catalog.observeIsUsed(id)) { exercises, isUsed ->
            tags = (tags + exercises.flatMap { it.tags }).sortedTags()
            exercises.find { it.id == id }
                ?.let { ExerciseState.Shown(it, tags, isUsed) }
                ?: ExerciseState.Deleted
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

    fun changeUnit(unit: WeightUnit) {
        saved["unit"] = unit
        edit { it.changeDefaultUnit(unit) }
    }

    private fun edit(change: (Exercise) -> Exercise) {
        viewModelScope.launch { catalog.edit(id, change) }
    }

    @AssistedFactory
    interface Factory {
        fun create(id: String): ExerciseViewModel
    }
}
