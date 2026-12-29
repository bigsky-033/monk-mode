package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.domain.search
import com.bigsky033.monkmode.gymlog.ui.exercises.ExercisesState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take

@HiltViewModel
class PickExerciseViewModel @Inject constructor(
    saved: SavedStateHandle,
    catalog: CatalogStore,
    workouts: WorkoutStore
) : ViewModel() {
    private val searchText = saved.getMutableStateFlow("search", "")

    val state: StateFlow<ExercisesState> = combine(
        catalog.observeAll(),
        // Only once, so that the picked Exercise does not jump to the top while the sheet closes
        workouts.observeRecentExerciseIds().take(1),
        searchText
    ) { exercises, recentIds, text ->
        ExercisesState(
            text,
            exercises.search(text, recentIds),
            isCatalogEmpty = exercises.all { it.hidden }
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        ExercisesState(searchText.value)
    )

    fun search(text: String) {
        searchText.value = text
    }
}
