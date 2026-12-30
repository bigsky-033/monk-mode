package com.bigsky033.monkmode.gymlog.ui.history

import com.bigsky033.monkmode.gymlog.domain.HistoryRow
import com.bigsky033.monkmode.gymlog.domain.ValueColumn
import com.bigsky033.monkmode.gymlog.domain.ValueType
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.get
import com.bigsky033.monkmode.gymlog.domain.minutesAndSeconds
import com.bigsky033.monkmode.gymlog.domain.unitOf

/** Marks a Warm-up Set. Its grey color alone would not be enough. */
const val WARM_UP = "W"

private val Digit = Regex("[0-9]")

/** Such as `62.5 kg`, `5` or `12.3 (12:18)`. Nothing when the value is empty. */
fun WorkoutSet.textIn(column: ValueColumn): String {
    val number = this[column] ?: return ""
    val text = column.type.textOf(number)
    val addition = when (column.type) {
        ValueType.Weight -> unitOf(column)?.symbol
        else -> column.type.minutesAndSeconds(number)?.let { "(${it.text})" }
    }
    return listOfNotNull(text, addition).joinToString(" ")
}

/** Such as `W · 와이드 · 벨트 없이`. The note about the whole entry comes last. */
fun HistoryRow.labelAndNote(withNoteOfEntry: Boolean, withWarmUp: Boolean = true): String =
    listOfNotNull(
        WARM_UP.takeIf { withWarmUp && set.warmUp },
        set.label,
        set.note,
        noteOfEntry.takeIf { withNoteOfEntry }
    ).filter { it.isNotEmpty() }.joinToString(" · ")

/**
 * The few texts that decide how wide the columns of a history are. So nobody has to measure thousands of them.
 *
 * @property values For each column every form of its texts, such as `00.0 kg`. All digits have the same width.
 * @property labelAndNote The longest one.
 * @property hasWarmUp Whether [WARM_UP] needs room, too.
 */
data class WidestTexts(
    val values: Map<ValueColumn, Set<String>>,
    val labelAndNote: String,
    val hasWarmUp: Boolean
)

fun widestTexts(rows: List<HistoryRow>, columns: List<ValueColumn>) = WidestTexts(
    values = columns.associateWith { column ->
        rows.mapTo(mutableSetOf()) { it.set.textIn(column).replace(Digit, "0") }
    },
    labelAndNote = rows.map { it.labelAndNote(withNoteOfEntry = true) }.maxByOrNull { it.length }
        .orEmpty(),
    hasWarmUp = rows.any { it.set.warmUp }
)
