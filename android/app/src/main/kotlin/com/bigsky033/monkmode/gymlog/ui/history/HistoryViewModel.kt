package com.bigsky033.monkmode.gymlog.ui.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.HistoryRow
import com.bigsky033.monkmode.gymlog.domain.SortOrder
import com.bigsky033.monkmode.gymlog.domain.ValueColumn
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.sortHistory
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

sealed interface HistoryState {
    /** While the database is read. */
    data object Loading : HistoryState

    data class Shown(
        val exercise: Exercise,
        /** In the order of the [sorting]. */
        val rows: List<HistoryRow>,
        val sorting: Sorting,
        val widestTexts: WidestTexts
    ) : HistoryState

    /** There is no such Exercise any more. */
    data object Gone : HistoryState
}

/** Without a [column], it is sorted by date. */
data class Sorting(val column: ValueColumn?, val order: SortOrder)

@HiltViewModel(assistedFactory = HistoryViewModel.Factory::class)
class HistoryViewModel @AssistedInject constructor(
    @Assisted private val exerciseId: String,
    private val saved: SavedStateHandle,
    workouts: WorkoutStore,
    catalog: CatalogStore
) : ViewModel() {
    /** What Android can save of a [Sorting]: the place of its column in the Exercise, or null for the date. */
    private data class SavedSorting(val place: Int?, val order: SortOrder)

    private val sorting =
        MutableStateFlow(SavedSorting(saved["place"], saved["order"] ?: SortOrder.Descending))

    private class History(val exercise: Exercise, val rows: List<HistoryRow>) {
        val widestTexts = widestTexts(rows, exercise.columns)
    }

    private val history =
        combine(workouts.observeHistory(exerciseId), catalog.observeAll()) { rows, exercises ->
            exercises.find { it.id == exerciseId }?.let { History(it, rows) }
        }

    val state: StateFlow<HistoryState> =
        combine(history, sorting) { history, (place, order) ->
            if (history == null) return@combine HistoryState.Gone
            val column = place?.let(history.exercise.columns::getOrNull)
            HistoryState.Shown(
                exercise = history.exercise,
                rows = sortHistory(history.rows, column, order),
                sorting = Sorting(column, order),
                widestTexts = history.widestTexts
            )
        }
            // With thousands of Sets, it would hold up the screen
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryState.Loading)

    /** Sorts by a [column], or without one by date, and the largest first. The next time, it reverses the order. */
    fun sort(column: ValueColumn?) {
        val shown = state.value as? HistoryState.Shown ?: return
        val place = column?.let(shown.exercise.columns::indexOf)
        // Not the one on screen, which can be a tap behind
        val isAgain = place == sorting.value.place && sorting.value.order == SortOrder.Descending
        val order = if (isAgain) SortOrder.Ascending else SortOrder.Descending
        sorting.value = SavedSorting(place, order)
        saved["place"] = place
        saved["order"] = order
    }

    @AssistedFactory
    interface Factory {
        fun create(exerciseId: String): HistoryViewModel
    }
}
