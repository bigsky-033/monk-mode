package com.bigsky033.monkmode.gymlog.ui.history

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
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

    if (state == HistoryState.Gone) LaunchedEffect(Unit) { onBack() }
    Column {
        ScreenTitle(shown?.exercise?.name.orEmpty(), onBack)
        when {
            shown == null -> Unit

            shown.rows.isEmpty() -> Text(
                text = stringResource(R.string.history_empty),
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            else -> HistoryTable(shown, viewModel::sort)
        }
    }
}
