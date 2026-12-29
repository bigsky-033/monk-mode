package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.search
import com.bigsky033.monkmode.gymlog.ui.exercises.ExercisesState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take

/** The only Exercise Types that can be logged until #8 brings the others. */
val LoggableTypes = listOf(ExerciseType.WeightAndReps)

private val Exercise.canBeLogged get() = parts.size == 1 && parts.all { it.type in LoggableTypes }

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
        // In the whole catalog, so that no name is offered that is taken
        val search = exercises.search(text, recentIds)
        ExercisesState(
            text,
            search.copy(found = search.found.filter { it.canBeLogged }),
            isCatalogEmpty = exercises.none { it.canBeLogged && !it.hidden }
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
