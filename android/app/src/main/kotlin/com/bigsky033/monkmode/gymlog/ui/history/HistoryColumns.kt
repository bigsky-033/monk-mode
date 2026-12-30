package com.bigsky033.monkmode.gymlog.ui.history

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ValueColumn
import com.bigsky033.monkmode.gymlog.domain.ValueType
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.partNameOf
import com.bigsky033.monkmode.gymlog.ui.calendar.dateText
import com.bigsky033.monkmode.gymlog.ui.shortName
import java.time.LocalDate
import java.time.Month

internal val ScreenEdge = 16.dp

/** After each column. The arrow of the sorted one is in it, so that no column needs more room when it is sorted. */
internal val Gap = 14.dp

/** Enough to tap its name. */
private val LeastWidth = 48.dp

/**
 * How wide a text gets before it has several lines. It is measured in font sizes, because Android makes a large size in
 * sp less than twice as large when the user asks for text of twice the size.
 */
private const val WIDEST_NAME = 5
private const val WIDEST_NOTE = 9

/** With less room than this, a note would get many lines. Then the table is wider than the screen instead. */
private const val NARROWEST_NOTE = 6

/** Without the line break for headings, a Korean word can break anywhere. */
internal val nameStyle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyMedium.copy(
        fontWeight = FontWeight.Bold,
        lineBreak = LineBreak.Heading
    )

internal val cellStyle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyLarge
        .copy(fontSize = 15.sp, fontFeatureSettings = "tnum")

/** What stands above a [column]. As in the logging view, the name of a Part alone means its reps. */
@Composable
internal fun Exercise.nameAbove(column: ValueColumn): String {
    val value = stringResource(column.type.shortName)
    val part = partNameOf(column) ?: return value
    val hasOnlyReps =
        column.type == ValueType.Reps && columns.count { it.parts == column.parts } == 1
    return if (hasOnlyReps) part else "$part\n$value"
}

/**
 * How many pixels wide each column is, with its [Gap]: first the date, then the values, and last the label and note. The
 * last one gets what is left of the [available] width.
 *
 * When they do not fit, the date has room for the mark of a Warm-up Set, too.
 */
@Composable
internal fun columnWidths(state: HistoryState.Shown, available: Int): List<Int> {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val nameStyle = nameStyle
    val cellStyle = cellStyle
    val columns = state.exercise.columns
    val dateName = stringResource(R.string.history_date)
    val names = columns.map { state.exercise.nameAbove(it) }
    val lastName = stringResource(R.string.history_label_and_note)
    // The names of the months have different widths
    val dates = Month.entries.map {
        dateText(LocalDate.of(2000, it, 28), R.string.history_date_pattern)
    }
    val texts = state.widestTexts
    return remember(measurer, density, dateName, names, lastName, dates, texts, available) {
        with(density) {
            fun widthOf(texts: Collection<String>, style: TextStyle) =
                texts.maxOfOrNull { measurer.measure(it, style).size.width } ?: 0

            fun widthOfName(name: String): Int {
                val widestWord = widthOf(name.split(' ', '\n'), nameStyle)
                return widthOf(listOf(name), nameStyle)
                    .coerceAtMost(maxOf(widestWord, nameStyle.fontSize.roundToPx() * WIDEST_NAME))
            }

            fun width(name: String, texts: Collection<String>) =
                (maxOf(widthOfName(name), widthOf(texts, cellStyle)) + Gap.roundToPx())
                    .coerceAtLeast(LeastWidth.roundToPx())

            val first = ScreenEdge.roundToPx() + width(dateName, dates)
            val values = columns.zip(names) { it, name -> width(name, texts.values.getValue(it)) }
            val left = available - first - values.sum()
            val lastNameWidth = widthOf(lastName.split(' '), nameStyle)
            val noteWidth = widthOf(listOf(texts.labelAndNote), cellStyle)
            fun last(widest: Int): Int {
                val note = noteWidth.coerceAtMost(cellStyle.fontSize.roundToPx() * widest)
                return ScreenEdge.roundToPx() + maxOf(lastNameWidth, note)
            }
            val mark = widthOf(listOf(WARM_UP), cellStyle) + Gap.roundToPx()
            if (left >= last(NARROWEST_NOTE)) {
                listOf(first) + values + left
            } else {
                listOf(if (texts.hasWarmUp) first + mark else first) + values + last(WIDEST_NOTE)
            }
        }
    }
}
