package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate

/** One performed Set in the history of an [Exercise]. */
data class HistoryRow(
    val date: LocalDate,
    /** The [WorkoutEntry] that has the [set]. A Workout can have several with the same Exercise. */
    val entryId: String,
    val noteOfEntry: String,
    val set: WorkoutSet
)

enum class SortOrder {
    /** The largest value or the newest date first. */
    Descending,

    /** The smallest value or the oldest date first. */
    Ascending
}

/**
 * Sorts the [rows] of a history by the values in a [column], or without one by date. Within a date, they have to be in
 * the order performed.
 *
 * That order never turns around, and rows with the same value always have the newest date first. Those without a value
 * are always last.
 */
fun sortHistory(rows: List<HistoryRow>, column: ValueColumn?, order: SortOrder): List<HistoryRow> {
    if (column == null) return rows.sortedBy(order) { it.date }
    val (filled, empty) = rows.sortedByDescending { it.date }
        .partition { it.set[column] != null }
    return filled.sortedBy(order) { it.set.comparableValue(column) } + empty
}

/** What is equal stays in its order. */
private fun <T : Comparable<T>> List<HistoryRow>.sortedBy(
    order: SortOrder,
    value: (HistoryRow) -> T?
): List<HistoryRow> = when (order) {
    SortOrder.Descending -> sortedByDescending(value)
    SortOrder.Ascending -> sortedBy(value)
}

/** Weights in different units become comparable. Every other kind of value always has the same unit. */
private fun WorkoutSet.comparableValue(column: ValueColumn): Double? {
    val number = this[column]?.toDouble() ?: return null
    val unit = unitOf(column).takeIf { column.type == ValueType.Weight } ?: return number
    return convert(number, unit, WeightUnit.Kg)
}
