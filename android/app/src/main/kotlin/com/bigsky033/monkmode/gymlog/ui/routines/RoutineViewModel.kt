package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

sealed interface RoutineState {
    /** While the database is read. */
    data object Loading : RoutineState

    data class Shown(val name: String, val entries: List<RoutineEntryState>) : RoutineState

    /** There is no such Routine any more. */
    data object Deleted : RoutineState
}

data class RoutineEntryState(val entry: RoutineEntry, val exercise: Exercise)

@HiltViewModel(assistedFactory = RoutineViewModel.Factory::class)
class RoutineViewModel @AssistedInject constructor(
    @Assisted id: String,
    routines: RoutineStore,
    catalog: CatalogStore
) : ViewModel() {
    val state: StateFlow<RoutineState> =
        combine(routines.observe(id), catalog.observeAll()) { routine, exercises ->
            if (routine == null) {
                RoutineState.Deleted
            } else {
                RoutineState.Shown(routine.name, entries(routine, exercises))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RoutineState.Loading)

    private fun entries(routine: Routine, exercises: List<Exercise>): List<RoutineEntryState> {
        val byId = exercises.associateBy { it.id }
        // A new Exercise can be in the Routine a moment before the catalog has brought it
        return routine.entries.mapNotNull { entry ->
            byId[entry.exerciseId]?.let { RoutineEntryState(entry, it) }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(id: String): RoutineViewModel
    }
}
