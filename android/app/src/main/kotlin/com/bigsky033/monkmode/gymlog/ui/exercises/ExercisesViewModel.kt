package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.domain.ExerciseSearch
import com.bigsky033.monkmode.gymlog.domain.hasTag
import com.bigsky033.monkmode.gymlog.domain.isName
import com.bigsky033.monkmode.gymlog.domain.isSameTag
import com.bigsky033.monkmode.gymlog.domain.search
import com.bigsky033.monkmode.gymlog.domain.sortedTags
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
    val isCatalogEmpty: Boolean = false,
    /** The Tags to filter by. */
    val tags: List<String> = emptyList(),
    /** The Tag that all found Exercises have. Null while there is no filter. */
    val tag: String? = null,
    /** Whether the typed text would find more without the filter. */
    val hasMoreWithoutTag: Boolean = false
)

@HiltViewModel
class ExercisesViewModel @Inject constructor(saved: SavedStateHandle, catalog: CatalogStore) :
    ViewModel() {
    private val searchText = saved.getMutableStateFlow("search", "")
    private val chosenTag = saved.getMutableStateFlow<String?>("tag", null)

    val state: StateFlow<ExercisesState> = combine(
        catalog.observeAll(),
        searchText,
        chosenTag
    ) { exercises, text, chosen ->
        val tags = exercises.filterNot { it.hidden }.flatMap { it.tags }.sortedTags()
        val tag = chosen?.let { name -> tags.find { isSameTag(it, name) } }
        // When no Exercise has the Tag any more, the filter ends for good. The list would be empty without a reason.
        if (tag == null) chosenTag.compareAndSet(chosen, null)
        // In the whole catalog, so that no name is offered that is taken
        val search = exercises.search(text)
        val found = search.found.filter { tag == null || it.hasTag(tag) }
        ExercisesState(
            text,
            search.copy(found = found),
            isCatalogEmpty = exercises.all { it.hidden },
            tags,
            tag,
            hasMoreWithoutTag = isName(text) && found.size < search.found.size
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        ExercisesState(searchText.value)
    )

    fun search(text: String) {
        searchText.value = text
    }

    /** Null shows all again. */
    fun filter(tag: String?) {
        chosenTag.value = tag
    }
}
