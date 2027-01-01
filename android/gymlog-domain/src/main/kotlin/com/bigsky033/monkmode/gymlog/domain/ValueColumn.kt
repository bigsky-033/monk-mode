package com.bigsky033.monkmode.gymlog.domain

/**
 * One value that each Set of an [Exercise] has, and the Parts it is for. A number goes into a Set and out of it only
 * through its column. So it cannot reach the wrong [Part].
 */
data class ValueColumn(
    val type: ValueType,
    /** Their places in [Exercise.parts]. Only a Shared Weight is for several. */
    val parts: List<Int>
)

/**
 * In the order on screen. A Shared Weight comes first. Only a Table Export goes through the Parts instead: it has a row for
 * each, and each has its own copy of a Shared Weight.
 */
val Exercise.columns: List<ValueColumn>
    get() {
        val withWeight = parts.indices.filter { parts[it].type.hasWeight }
        val shared = ValueColumn(ValueType.Weight, withWeight).takeIf { sharedWeight }
        val own = parts.flatMapIndexed { index, part ->
            part.type.values.map { ValueColumn(it, listOf(index)) }
        }
        return listOfNotNull(shared) + own.filter { shared == null || it.type != ValueType.Weight }
    }

/** Whether the values of a Set fit into one row on the screen. Otherwise, each [Part] of the Superset gets its own line. */
val Exercise.fitsOneRow: Boolean
    get() = !isSuperset || (columns.size <= 3 && parts.none { it.type == ExerciseType.Cardio })

/** The name of the only [Part] that the [column] is for. Null for a Shared Weight, and without a Superset. */
fun Exercise.partNameOf(column: ValueColumn): String? =
    if (isSuperset && column.parts.size == 1) parts[column.parts.single()].name else null

/** The Default Unit of a weight, and null for any other [column]. */
fun Exercise.defaultUnitOf(column: ValueColumn): WeightUnit? =
    parts[column.parts.first()].defaultUnit.takeIf { column.type == ValueType.Weight }

/** For the Sets of entries that are added from now on. The ones that are there keep their unit. */
fun Exercise.changeDefaultUnit(column: ValueColumn, unit: WeightUnit): Exercise = copy(
    parts = parts.mapIndexed { index, it -> if (index in column.parts) it.withUnit(unit) else it }
)

/** Null while the value is empty. */
operator fun WorkoutSet.get(column: ValueColumn): Int? = values[column.parts.first()][column.type]

/** Changes the values of the Parts that the [column] is for. */
internal fun WorkoutSet.change(column: ValueColumn, change: (PartValues) -> PartValues) = copy(
    values = values.mapIndexed { index, it -> if (index in column.parts) change(it) else it }
)
