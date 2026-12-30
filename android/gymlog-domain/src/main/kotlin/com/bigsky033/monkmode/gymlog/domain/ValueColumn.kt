package com.bigsky033.monkmode.gymlog.domain

/**
 * One value that each Set of an [Exercise] has, and the Parts it is for. A number goes into a Set and out of it only
 * through its column. So it cannot reach the wrong [Part].
 */
data class ValueColumn(
    val type: ValueType,
    /** Their places in [Exercise.parts]. Usually one. */
    val parts: List<Int>
)

/** In the order on screen. */
val Exercise.columns: List<ValueColumn>
    get() = parts.flatMapIndexed { index, part ->
        part.type.values.map { ValueColumn(it, listOf(index)) }
    }

/** Null while the value is empty. */
operator fun WorkoutSet.get(column: ValueColumn): Int? = values[column.parts.first()][column.type]

/** Changes the values of the Parts that the [column] is for. */
internal fun WorkoutSet.change(column: ValueColumn, change: (PartValues) -> PartValues) = copy(
    values = values.mapIndexed { index, it -> if (index in column.parts) change(it) else it }
)
