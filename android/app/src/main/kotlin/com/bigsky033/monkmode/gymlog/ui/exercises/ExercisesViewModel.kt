package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.domain.ExerciseSearch
import com.bigsky033.monkmode.gymlog.domain.search
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ExercisesState(
    val search: ExerciseSearch = ExerciseSearch(found = emptyList(), newName = null),
    /** Still false while the catalog is read. */
    val isCatalogEmpty: Boolean = false
)

@HiltViewModel
class ExercisesViewModel @Inject constructor(catalog: CatalogStore) : ViewModel() {
    private val searchText = MutableStateFlow("")

    val state: StateFlow<ExercisesState> =
        combine(catalog.observeAll(), searchText) { exercises, text ->
            ExercisesState(exercises.search(text), isCatalogEmpty = exercises.isEmpty())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExercisesState())

    fun search(text: String) {
        searchText.value = text
    }
}
