package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.SaveResult
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.isName
import com.bigsky033.monkmode.gymlog.domain.newExercise
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CreateExerciseState(
    val name: String = "",
    val type: ExerciseType = ExerciseType.WeightAndReps,
    val unit: WeightUnit = WeightUnit.Kg,
    /** The Exercise that has the name already, known after trying to create a second one. */
    val nameTakenBy: Exercise? = null,
    val isCreated: Boolean = false
) {
    val canCreate get() = isName(name)
}

@HiltViewModel
class CreateExerciseViewModel @Inject constructor(private val catalog: CatalogStore) : ViewModel() {
    private val mutableState = MutableStateFlow(CreateExerciseState())
    val state: StateFlow<CreateExerciseState> = mutableState.asStateFlow()

    fun changeName(name: String) = mutableState.update { it.copy(name = name, nameTakenBy = null) }

    fun changeType(type: ExerciseType) = mutableState.update { it.copy(type = type) }

    fun changeUnit(unit: WeightUnit) = mutableState.update { it.copy(unit = unit) }

    private var saving: Job? = null

    /** Does nothing on a second quick tap, so that it cannot save a second time. */
    fun create() {
        if (!state.value.canCreate || state.value.isCreated) return
        if (saving?.isActive == true) return
        val exercise = with(state.value) { newExercise(name, type, unit) }
        saving = viewModelScope.launch {
            catalog.save(exercise).onSuccess { result ->
                mutableState.update {
                    when (result) {
                        SaveResult.Saved -> it.copy(isCreated = true)
                        is SaveResult.NameTaken -> it.copy(nameTakenBy = result.by)
                    }
                }
            }
        }
    }
}
