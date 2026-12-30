package com.bigsky033.monkmode.gymlog.ui.history

import com.bigsky033.monkmode.gymlog.domain.HistoryRow
import com.bigsky033.monkmode.gymlog.domain.ValueColumn
import com.bigsky033.monkmode.gymlog.domain.ValueType
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.get
import com.bigsky033.monkmode.gymlog.domain.minutesAndSeconds
import com.bigsky033.monkmode.gymlog.domain.unitOf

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
fun HistoryRow.labelAndNote(withNoteOfEntry: Boolean): String = listOfNotNull(
    "W".takeIf { set.warmUp },
    set.label,
    set.note,
    noteOfEntry.takeIf { withNoteOfEntry }
).filter { it.isNotEmpty() }.joinToString(" · ")
