package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.serialization.saved
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.SaveResult
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.isName
import com.bigsky033.monkmode.gymlog.domain.newExercise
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

data class CreateExerciseState(
    val name: String = "",
    /** Null for a Superset, because each of its Parts has its own. */
    val type: ExerciseType? = ExerciseType.WeightAndReps,
    /** Only matters for a [type] with a weight. */
    val unit: WeightUnit = WeightUnit.Kg,
    /** Only matters without a [type]. */
    val superset: NewSuperset = NewSuperset(),
    /** The Part whose name another Part has already, known after trying to create the Superset. */
    val partWithTakenName: NewPart? = null,
    /** How often a name was refused. So the screen also notices when it was the same one again. */
    val refusals: Int = 0,
    /** The Exercise that has the name already, known after trying to create a second one. */
    val nameTakenBy: Exercise? = null,
    /** Also a hidden Exercise that is shown again instead. */
    val created: Exercise? = null
) {
    val canCreate get() = isName(name) && (type != null || superset.hasAllNames)
}

/** What the user enters is also in [saved], so that it is still there after Android has ended the app. */
@HiltViewModel(assistedFactory = CreateExerciseViewModel.Factory::class)
class CreateExerciseViewModel @AssistedInject constructor(
    @Assisted firstName: String,
    private val saved: SavedStateHandle,
    private val catalog: CatalogStore
) : ViewModel() {
    private var savedSuperset by saved.saved { NewSuperset() }

    private val mutableState = MutableStateFlow(
        CreateExerciseState().let {
            it.copy(
                name = saved["name"] ?: firstName,
                type = if ("type" in saved) saved["type"] else it.type,
                unit = saved["unit"] ?: it.unit,
                superset = savedSuperset
            )
        }
    )
    val state: StateFlow<CreateExerciseState> = mutableState.asStateFlow()

    fun changeName(name: String) {
        saved["name"] = name
        mutableState.update { it.copy(name = name, nameTakenBy = null) }
    }

    /** Null makes it a Superset. */
    fun changeType(type: ExerciseType?) {
        saved["type"] = type
        mutableState.update { it.copy(type = type) }
    }

    fun changeUnit(unit: WeightUnit) {
        saved["unit"] = unit
        mutableState.update { it.copy(unit = unit) }
    }

    fun changeSuperset(change: (NewSuperset) -> NewSuperset) {
        savedSuperset = change(savedSuperset)
        mutableState.update { it.copy(superset = savedSuperset, partWithTakenName = null) }
    }

    private var saving: Job? = null

    /** Does nothing on a second quick tap, so that it cannot save a second time. */
    fun create() {
        if (!state.value.canCreate || state.value.created != null) return
        if (saving?.isActive == true) return
        val exercise = with(state.value) {
            val partWithTakenName = superset.partWithTakenName.takeIf { type == null }
            if (partWithTakenName != null) {
                mutableState.value = copy(
                    partWithTakenName = partWithTakenName,
                    nameTakenBy = null,
                    refusals = refusals + 1
                )
                return
            }
            if (type == null) superset.toExercise(name) else newExercise(name, type, unit)
        }
        saving = viewModelScope.launch {
            catalog.save(exercise).onSuccess { result ->
                mutableState.update {
                    when (result) {
                        SaveResult.Saved -> it.copy(created = exercise)

                        is SaveResult.NameTaken ->
                            it.copy(nameTakenBy = result.by, refusals = it.refusals + 1)
                    }
                }
            }
        }
    }

    /** Shows the hidden Exercise that has the name, instead of creating a second one. */
    fun showAgain() {
        val hidden = state.value.nameTakenBy?.takeIf { it.hidden } ?: return
        if (state.value.created != null || saving?.isActive == true) return
        saving = viewModelScope.launch {
            catalog.edit(hidden.id) { it.copy(hidden = false) }.onSuccess {
                mutableState.update { it.copy(created = hidden.copy(hidden = false)) }
            }
        }
    }

    private var isHandedOver = false

    /**
     * The created Exercise, but only the first time. When Android creates the screen again while the sheet moves out,
     * the old and the new screen both ask for it.
     */
    fun handOver(): Exercise? {
        if (isHandedOver) return null
        isHandedOver = state.value.created != null
        return state.value.created
    }

    @AssistedFactory
    interface Factory {
        fun create(firstName: String): CreateExerciseViewModel
    }
}
