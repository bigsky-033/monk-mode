package com.bigsky033.monkmode.gymlog.ui.history

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.HistoryRow
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.get
import com.bigsky033.monkmode.gymlog.domain.partNameOf
import com.bigsky033.monkmode.gymlog.ui.calendar.dateText
import com.bigsky033.monkmode.gymlog.ui.calendar.ofPart
import com.bigsky033.monkmode.gymlog.ui.calendar.spokenNumbers
import com.bigsky033.monkmode.gymlog.ui.spokenName

/**
 * The rows of a history below the names of the columns.
 *
 * What does not fit scrolls sideways, the names together with the rows. The date stays in place.
 */
@Composable
fun HistoryTable(state: HistoryState.Shown) {
    val sideways = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widths = columnWidths(state, constraints.maxWidth)
        val isWide = widths.sum() > constraints.maxWidth
        Column(
            Modifier
                // Below the last row, a finger can move the table, too
                .fillMaxHeight()
                .horizontalScroll(sideways)
                .width(with(LocalDensity.current) { widths.sum().toDp() })
        ) {
            ColumnNames(state.exercise, widths, sideways)
            HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.onBackground)
            val column = state.sorting.column
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                itemsIndexed(state.rows) { index, row ->
                    // Only when sorted by date, the Sets of one date are together
                    val above = state.rows.getOrNull(index - 1).takeIf { column == null }
                    val isNewDate = row.date != above?.date
                    if (isNewDate && index > 0) HorizontalDivider()
                    PerformedSet(
                        row = row,
                        exercise = state.exercise,
                        hasDate = isNewDate,
                        hasNoteOfEntry = row.entryId != above?.entryId,
                        // Above the other Sets of its date, it belongs to them, too
                        isDateQuiet = row.set.warmUp && column != null,
                        isWide = isWide,
                        widths = widths,
                        sideways = sideways
                    )
                }
            }
        }
        // Without it, nobody would look for more when a column ends right at the edge of the screen
        if (sideways.canScrollForward) {
            val shadow = listOf(Color.Transparent, MaterialTheme.colorScheme.outline)
            Box(
                Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(12.dp)
                    .background(Brush.horizontalGradient(shadow))
            )
        }
    }
}

@Composable
private fun ColumnNames(exercise: Exercise, widths: List<Int>, sideways: ScrollState) {
    TableRow(
        widths = widths,
        sideways = sideways,
        alignment = Alignment.Bottom,
        first = {
            val date = stringResource(R.string.history_date)
            ColumnName(date, date, Modifier.padding(start = ScreenEdge))
        }
    ) {
        exercise.columns.forEach {
            val name = stringResource(it.type.spokenName)
            ColumnName(exercise.nameAbove(it), ofPart(exercise.partNameOf(it), name))
        }
        Text(
            text = stringResource(R.string.history_label_and_note),
            modifier = Modifier.padding(end = ScreenEdge, top = 14.dp, bottom = 14.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = nameStyle
        )
    }
}

@Composable
private fun ColumnName(text: String, spokenText: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .padding(top = 14.dp, end = Gap, bottom = 14.dp)
            .semantics { contentDescription = spokenText },
        style = nameStyle
    )
}

@Composable
private fun PerformedSet(
    row: HistoryRow,
    exercise: Exercise,
    hasDate: Boolean,
    hasNoteOfEntry: Boolean,
    isDateQuiet: Boolean,
    isWide: Boolean,
    widths: List<Int>,
    sideways: ScrollState
) {
    val colors = MaterialTheme.colorScheme
    val spokenText = spokenText(row, exercise, hasDate, hasNoteOfEntry)
    val labelAndNote = row.labelAndNote(hasNoteOfEntry, withWarmUp = !isWide)
    TableRow(
        widths = widths,
        sideways = sideways,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = spokenText },
        first = {
            Row(Modifier.padding(start = ScreenEdge, top = 7.dp, end = Gap, bottom = 7.dp)) {
                Text(
                    text = if (hasDate) dateText(row.date, R.string.history_date_pattern) else "",
                    modifier = Modifier.weight(1f),
                    color = if (isDateQuiet) colors.onSurfaceVariant else colors.onBackground,
                    style = cellStyle
                )
                // The label and note are out of sight then, but the date never is
                if (isWide && row.set.warmUp) {
                    Text(WARM_UP, color = colors.onSurfaceVariant, style = cellStyle)
                }
            }
        }
    ) {
        exercise.columns.forEach {
            Text(
                text = row.set.textIn(it),
                modifier = Modifier.padding(top = 7.dp, end = Gap, bottom = 7.dp),
                color = if (row.set.warmUp) colors.onSurfaceVariant else colors.onBackground,
                softWrap = false,
                style = cellStyle
            )
        }
        Text(
            text = listOfNotNull(doneText(row.set, exercise), labelAndNote)
                .filter { it.isNotEmpty() }.joinToString(" · "),
            modifier = Modifier.padding(top = 7.dp, end = ScreenEdge, bottom = 7.dp),
            color = colors.onSurfaceVariant,
            style = cellStyle
        )
    }
}

/** A row without any number says at least that something was done. */
@Composable
private fun doneText(set: WorkoutSet, exercise: Exercise): String? =
    if (exercise.columns.all { set[it] == null }) stringResource(R.string.logging_tick) else null

/** What a screen reader says for a row. It hears a date only where it is shown. */
@Composable
private fun spokenText(
    row: HistoryRow,
    exercise: Exercise,
    hasDate: Boolean,
    hasNoteOfEntry: Boolean
): String {
    val set = row.set
    val texts = listOfNotNull(
        if (hasDate) dateText(row.date, R.string.date_pattern_with_year) else null,
        if (set.warmUp) stringResource(R.string.logging_warm_up_set) else null,
        doneText(set, exercise),
        set.label
    ) + spokenNumbers(set, exercise) + listOfNotNull(
        set.note,
        row.noteOfEntry.takeIf { hasNoteOfEntry }
    )
    return texts.filter { it.isNotEmpty() }.joinToString(", ")
}
