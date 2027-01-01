package com.bigsky033.monkmode.gymlog.domain

/** The first character of the file. Excel reads Korean text as something else without it. */
private const val BYTE_ORDER_MARK = "\uFEFF"

/** As RFC 4180 wants it, also after the last row. */
private const val LINE_END = "\r\n"

/** One [Part] of one performed Set, and everything that it belongs to. */
private class TableRow(
    val workout: Workout,
    val routine: Routine?,
    val entry: WorkoutEntry,
    val exercise: Exercise,
    /** Counts the performed Sets of the [entry] from 1. */
    val number: Int,
    val set: WorkoutSet,
    val part: Part,
    val values: PartValues
)

/** What is in each column. Null leaves the field empty. Whatever the user has typed is [harmless]. */
private val Columns: List<Pair<String, (TableRow) -> String?>> = listOf(
    "date" to { it.workout.date.toString() },
    "routine" to { row -> row.routine?.let { harmless(it.name) } },
    "exercise" to { harmless(it.exercise.name) },
    "part" to { harmless(it.part.name) },
    "set" to { "${it.number}" },
    "warm_up" to { "${it.set.warmUp}" },
    "label" to { harmless(it.set.label) },
    "weight" to { it.values.weight?.let(::hundredthsText) },
    // It is also known for an empty weight, but says nothing there
    "unit" to { row -> row.values.unit?.symbol.takeIf { row.values.weight != null } },
    "reps" to { it.values.reps?.toString() },
    "seconds" to { it.values.seconds?.toString() },
    "speed_kmh" to { it.values.speed?.let(::hundredthsText) },
    "incline_percent" to { it.values.incline?.let(::hundredthsText) },
    "set_note" to { harmless(it.set.note) },
    "entry_note" to { harmless(it.entry.note) },
    "workout_note" to { harmless(it.workout.note) },
    "tags" to { harmless(it.exercise.tags.sortedTags().joinToString(";")) }
)

/** Whether a Table Export of the [period] has a row. Null stands for everything. */
fun Backup.hasPerformedSets(period: Period?): Boolean =
    workoutsIn(period).any { it.performedSets.isNotEmpty() }

/**
 * The text for the file of a Table Export. It has the Workouts of the [period], or all without one, and the oldest comes
 * first. Null when no Set in there is performed.
 */
fun encodeTable(log: Backup, period: Period? = null): String? {
    val rows = log.tableRows(period)
    if (rows.isEmpty()) return null
    val lines = listOf(Columns.map { (name, _) -> name }) +
        rows.map { row -> Columns.map { (_, textOf) -> textOf(row).orEmpty() } }
    return lines.joinToString(separator = "", prefix = BYTE_ORDER_MARK) { line ->
        line.joinToString(separator = ",", postfix = LINE_END, transform = ::quoted)
    }
}

private fun Backup.workoutsIn(period: Period?): List<Workout> =
    workouts.map { it.workout }.filter { period == null || it.date in period }

private fun Backup.tableRows(period: Period?): List<TableRow> {
    val exercisesById = exercises.associateBy { it.id }
    val routinesById = routines.associateBy { it.id }
    return workoutsIn(period).sortedBy { it.date }.flatMap { workout ->
        workout.entries.flatMap { entry ->
            val exercise = exercisesById.getValue(entry.exerciseId)
            entry.sets.filter { it.performed }.flatMapIndexed { index, set ->
                exercise.parts.zip(set.values) { part, values ->
                    val routine = routinesById[entry.routineId]
                    TableRow(workout, routine, entry, exercise, index + 1, set, part, values)
                }
            }
        }
    }
}

/**
 * A spreadsheet takes [text] that starts with one of these for a formula, and would run it. The `'` in front of it prevents
 * that. No number in the gym log is negative, so this is only about text.
 */
private fun harmless(text: String): String =
    if (text.firstOrNull() in setOf('=', '+', '-', '@')) "'$text" else text

/** In quotes when the [text] has a character that would end the field. */
private fun quoted(text: String): String =
    if (text.any { it in ",\"\r\n" }) "\"${text.replace("\"", "\"\"")}\"" else text
