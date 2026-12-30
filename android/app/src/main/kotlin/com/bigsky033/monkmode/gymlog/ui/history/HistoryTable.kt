package com.bigsky033.monkmode.gymlog.ui.history

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.HistoryRow
import com.bigsky033.monkmode.gymlog.domain.SortOrder
import com.bigsky033.monkmode.gymlog.domain.ValueColumn
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.get
import com.bigsky033.monkmode.gymlog.domain.partNameOf
import com.bigsky033.monkmode.gymlog.ui.calendar.dateText
import com.bigsky033.monkmode.gymlog.ui.calendar.ofPart
import com.bigsky033.monkmode.gymlog.ui.calendar.spokenNumbers
import com.bigsky033.monkmode.gymlog.ui.spokenName

/**
 * The rows of a history below the names of the columns. A tap on a name asks for another order with [onSort], where null
 * stands for the date.
 *
 * What does not fit scrolls sideways, the names together with the rows. The date stays in place.
 */
@Composable
fun HistoryTable(state: HistoryState.Shown, onSort: (ValueColumn?) -> Unit) {
    val sideways = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // As with the phone on its side. There, the names would leave almost no room for the rows.
        val isLow = maxHeight < 200.dp
        val widths = columnWidths(state, constraints.maxWidth)
        val isWide = widths.sum() > constraints.maxWidth
        Column(
            Modifier
                // Below the last row, a finger can move the table, too
                .fillMaxHeight()
                .horizontalScroll(sideways)
                .width(with(LocalDensity.current) { widths.sum().toDp() })
        ) {
            val names = @Composable {
                ColumnNames(state, widths, sideways, onSort)
                HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.onBackground)
            }
            if (!isLow) names()
            val (column, order) = state.sorting
            // Another order starts at the top again
            val list = key(state.exercise.columns.indexOf(column), order.ordinal) {
                rememberLazyListState()
            }
            LazyColumn(state = list, contentPadding = PaddingValues(bottom = 24.dp)) {
                if (isLow) item { Column { names() } }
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
private fun ColumnNames(
    state: HistoryState.Shown,
    widths: List<Int>,
    sideways: ScrollState,
    onSort: (ValueColumn?) -> Unit
) {
    @Composable
    fun Name(column: ValueColumn?, text: String, spokenText: String, modifier: Modifier) {
        val order = state.sorting.order.takeIf { state.sorting.column == column }
        ColumnName(text, spokenText, order, isDate = column == null, { onSort(column) }, modifier)
    }
    TableRow(
        widths = widths,
        sideways = sideways,
        alignment = Alignment.Bottom,
        first = {
            val date = stringResource(R.string.history_date)
            Name(null, date, date, Modifier.padding(start = ScreenEdge))
        }
    ) {
        state.exercise.columns.forEach {
            val name = stringResource(it.type.spokenName)
            val spokenText = ofPart(state.exercise.partNameOf(it), name)
            Name(it, state.exercise.nameAbove(it), spokenText, Modifier)
        }
        Text(
            text = stringResource(R.string.history_label_and_note),
            modifier = Modifier.padding(end = ScreenEdge, top = 14.dp, bottom = 14.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = nameStyle
        )
    }
}

/** The name of a column that a tap sorts by. The [order] is null when the rows are sorted by another one. */
@Composable
private fun ColumnName(
    text: String,
    spokenText: String,
    order: SortOrder?,
    isDate: Boolean,
    onClick: () -> Unit,
    modifier: Modifier
) {
    val colors = MaterialTheme.colorScheme
    val color = if (order == null) colors.onBackground else colors.primary
    val orderText = order?.let { stringResource(it.name(isDate)) }
    val tap = stringResource(
        if (order == SortOrder.Descending) R.string.history_reverse else R.string.history_sort
    )
    var endOfText by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = tap, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = spokenText
                // A screen reader says it again when it changes
                if (orderText != null) stateDescription = orderText
            }
            .then(modifier)
            .heightIn(min = 48.dp)
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.BottomStart
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(end = Gap),
            color = color,
            onTextLayout = {
                val line = it.lineCount - 1
                val middle = (it.getLineTop(line) + it.getLineBottom(line)) / 2
                endOfText = Offset(it.getLineRight(line), middle - it.size.height)
            },
            style = nameStyle
        )
        if (order != null) {
            Icon(
                painter = painterResource(R.drawable.sorted),
                contentDescription = null,
                modifier = Modifier
                    // From the bottom, as the text
                    .offset {
                        IntOffset(endOfText.x.toInt(), endOfText.y.toInt() + 6.dp.roundToPx())
                    }
                    .size(Gap, 12.dp)
                    .rotate(if (order == SortOrder.Descending) 0f else 180f),
                tint = color
            )
        }
    }
}

private fun SortOrder.name(isDate: Boolean): Int = when (this) {
    SortOrder.Descending ->
        if (isDate) R.string.history_newest_first else R.string.history_largest_first

    SortOrder.Ascending ->
        if (isDate) R.string.history_oldest_first else R.string.history_smallest_first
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
