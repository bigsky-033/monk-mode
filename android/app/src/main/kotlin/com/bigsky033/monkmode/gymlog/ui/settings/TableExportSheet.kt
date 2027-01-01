package com.bigsky033.monkmode.gymlog.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Period
import com.bigsky033.monkmode.gymlog.ui.Choice
import com.bigsky033.monkmode.gymlog.ui.MainButton
import com.bigsky033.monkmode.gymlog.ui.Sheet
import com.bigsky033.monkmode.gymlog.ui.hasJustChanged
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps
import com.bigsky033.monkmode.gymlog.ui.timeText
import java.time.LocalDate

/** Asks for the Period of a Table Export, and saves or shares it. */
@Composable
fun TableExportSheet(onClose: () -> Unit) = Sheet(stringResource(R.string.table), onClose) {
    TableExport(hiltViewModel(), onPlaceChosen = { slideOut(onClose) })
}

@Composable
fun TableExport(viewModel: TableExportViewModel, onPlaceChosen: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val onSave = rememberFileDialog(viewModel.export, onPlaceChosen)
    Column(
        modifier = Modifier
            // With the dates, everything moves. The second tap of a double tap would land on something else.
            .ignoreTaps(hasJustChanged(state))
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Choice(
            label = stringResource(R.string.table_period),
            options = listOf(false, true),
            selected = state.period != null,
            text = { hasDates ->
                stringResource(if (hasDates) R.string.table_dates else R.string.table_everything)
            },
            onSelect = { if (it) viewModel.chooseDates() else viewModel.chooseEverything() }
        )
        state.period?.let { Dates(it, viewModel) }
        if (state.isEmpty) {
            Text(
                text = stringResource(
                    if (state.period == null) {
                        R.string.finish_nothing_ticked
                    } else {
                        R.string.table_nothing_in_period
                    }
                ),
                // A screen reader says it as soon as it is there
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val half = Modifier.weight(1f)
            MainButton(stringResource(R.string.export_save), onSave, half, !state.isEmpty)
            MainButton(
                stringResource(R.string.export_share),
                viewModel.export::share,
                half,
                !state.isEmpty
            )
        }
    }
}

/** Each of the two dates limits the other one, so that the last one is never before the first one. */
@Composable
private fun Dates(period: Period, viewModel: TableExportViewModel) = Column {
    DateRow(
        label = stringResource(R.string.table_first_date),
        date = period.first,
        allowed = AllowedDates(until = period.last),
        onChoose = viewModel::changeFirst
    )
    DateRow(
        label = stringResource(R.string.table_last_date),
        date = period.last,
        allowed = AllowedDates(from = period.first),
        onChoose = viewModel::changeLast
    )
}

/** The button is below the label if it does not fit next to it. */
@Composable
private fun DateRow(
    label: String,
    date: LocalDate,
    allowed: AllowedDates,
    onChoose: (LocalDate) -> Unit
) {
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.padding(end = 16.dp), fontWeight = FontWeight.SemiBold)
        RowButton(
            text = timeText(date, R.string.import_date_pattern),
            what = label,
            onClick = { isChoosing = true }
        )
    }
    if (isChoosing) {
        ChooseDateDialog(label, date, allowed, onChoose, onClose = { isChoosing = false })
    }
}
