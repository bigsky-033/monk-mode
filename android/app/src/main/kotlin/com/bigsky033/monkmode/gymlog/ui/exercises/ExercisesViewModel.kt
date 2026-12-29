package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.domain.ExerciseSearch
import com.bigsky033.monkmode.gymlog.domain.search
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ExercisesState(
    val searchText: String = "",
    val search: ExerciseSearch = ExerciseSearch(found = emptyList(), newName = null),
    /** Still false while the catalog is read. */
    val isCatalogEmpty: Boolean = false
)

@HiltViewModel
class ExercisesViewModel @Inject constructor(saved: SavedStateHandle, catalog: CatalogStore) :
    ViewModel() {
    private val searchText = saved.getMutableStateFlow("search", "")

    val state: StateFlow<ExercisesState> =
        combine(catalog.observeAll(), searchText) { exercises, text ->
            ExercisesState(
                text,
                exercises.search(text),
                isCatalogEmpty = exercises.all {
                    it.hidden
                }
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
