package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseSearch
import com.bigsky033.monkmode.gymlog.domain.MergeProblem
import com.bigsky033.monkmode.gymlog.domain.mergeProblem
import com.bigsky033.monkmode.gymlog.domain.search
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class MergeExerciseState(
    /** All others that the search finds. Those that fit come first. */
    val others: ExercisesState,
    /** Why the rest does not fit, by the ID of the Exercise. */
    val problems: Map<String, MergeProblem> = emptyMap(),
    /** Still false while the catalog is read. */
    val isNothingFound: Boolean = false,
    /** The one that the user has chosen, and is asked about now. */
    val chosen: Exercise? = null
)

/** Finds the Exercise that the [removed] one is merged into. */
@HiltViewModel(assistedFactory = MergeExerciseViewModel.Factory::class)
class MergeExerciseViewModel @AssistedInject constructor(
    @Assisted private val removed: Exercise,
    saved: SavedStateHandle,
    catalog: CatalogStore
) : ViewModel() {
    private val searchText = saved.getMutableStateFlow("search", "")
    private val chosenId = saved.getMutableStateFlow<String?>("chosen", null)

    val state: StateFlow<MergeExerciseState> = combine(
        catalog.observeAll(),
        searchText,
        chosenId
    ) { exercises, text, chosenId ->
        // Without the hidden ones. The history would disappear from the list together with them.
        val found = exercises.filterNot { it.id == removed.id }.search(text).found
        val problems = found.mapNotNull { other ->
            removed.mergeProblem(other)?.let { other.id to it }
        }.toMap()
        MergeExerciseState(
            others = ExercisesState(
                text,
                // Without a new name, because a new Exercise is no duplicate
                ExerciseSearch(found.sortedBy { it.id in problems }, newName = null)
            ),
            problems = problems,
            isNothingFound = found.isEmpty(),
            chosen = found.find { it.id == chosenId && it.id !in problems }
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        MergeExerciseState(ExercisesState(searchText.value))
    )

    fun search(text: String) {
        searchText.value = text
    }

    /** Null when the user does not want this one after all. */
    fun choose(exercise: Exercise?) {
        chosenId.value = exercise?.id
    }

    @AssistedFactory
    interface Factory {
        fun create(removed: Exercise): MergeExerciseViewModel
    }
}
