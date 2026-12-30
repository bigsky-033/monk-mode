package com.bigsky033.monkmode.gymlog.ui.history

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.gymlog.ui.ScreenTitle

/** The history of one Exercise. It only shows, and changes nothing. */
@Composable
fun HistoryScreen(
    exerciseId: String,
    onBack: () -> Unit,
    viewModel: HistoryViewModel =
        hiltViewModel<HistoryViewModel, HistoryViewModel.Factory> { it.create(exerciseId) }
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shown = state as? HistoryState.Shown

    Column {
        ScreenTitle(shown?.exercise?.name.orEmpty(), onBack)
        if (shown != null) HistoryTable(shown)
    }
}
