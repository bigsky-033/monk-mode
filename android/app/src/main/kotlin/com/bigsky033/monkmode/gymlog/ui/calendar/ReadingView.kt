package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.MinutesAndSeconds
import com.bigsky033.monkmode.gymlog.domain.ValueColumn
import com.bigsky033.monkmode.gymlog.domain.ValueType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.get
import com.bigsky033.monkmode.gymlog.domain.minutesAndSeconds
import com.bigsky033.monkmode.gymlog.domain.partNameOf
import com.bigsky033.monkmode.gymlog.domain.setNumbers
import com.bigsky033.monkmode.gymlog.domain.unitOf
import com.bigsky033.monkmode.gymlog.ui.spaceForMessage
import com.bigsky033.monkmode.gymlog.ui.spokenName

/** The [entries] of a finished Workout, and its [note]. It shows only what was done. */
@Composable
fun ReadingView(entries: List<EntryState>, note: String, onEdit: () -> Unit, onDelete: () -> Unit) {
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = spaceForMessage())
    ) {
        entries.forEach { FinishedEntry(it) }
        if (note.isNotEmpty()) Text(note, Modifier.padding(vertical = 12.dp))
        FlowRow(
            modifier = Modifier.padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onEdit) { Text(stringResource(R.string.workout_edit)) }
            OutlinedButton(onDelete) { Text(stringResource(R.string.workout_delete)) }
        }
    }
}

@Composable
private fun FinishedEntry(state: EntryState) {
    val unit = state.unitOfWeights
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        ExerciseName(state.exercise.name, unit)
        if (state.entry.note.isNotEmpty()) {
            Text(
                text = state.entry.note,
                modifier = Modifier.padding(bottom = 2.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            state.entry.sets.zip(state.entry.setNumbers).forEach { (set, number) ->
                FinishedSet(
                    number = number,
                    set = set,
                    exercise = state.exercise,
                    unit = unit,
                    // Korean letters are higher than numbers
                    modifier = Modifier.alignByBaseline()
                        // A note has a line of its own
                        .then(if (set.note.isEmpty()) Modifier else Modifier.fillMaxWidth())
                )
            }
        }
    }
    HorizontalDivider()
}

/**
 * Next to the name, so that only a weight in another unit has to show its own. Null when the Parts of a Superset have
 * different ones, because nobody could tell which Part it is for.
 */
private val EntryState.unitOfWeights: WeightUnit?
    get() = exercise.columns.filter { it.type == ValueType.Weight }
        .mapNotNull { column -> entry.sets.lastOrNull { it[column] != null }?.unitOf(column) }
        .distinct().singleOrNull()

@Composable
private fun ExerciseName(name: String, unit: WeightUnit?) {
    val unitStyle = SpanStyle(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = MaterialTheme.typography.bodyMedium.fontSize,
        fontWeight = FontWeight.Normal
    )
    Text(
        text = buildAnnotatedString {
            append(name)
            if (unit != null) withStyle(unitStyle) { append(" ${unit.symbol}") }
        },
        modifier = Modifier
            .padding(bottom = 2.dp)
            // Without the unit, because a screen reader says it with each weight
            .semantics {
                heading()
                contentDescription = name
            },
        fontWeight = FontWeight.SemiBold,
        style = MaterialTheme.typography.titleMedium
    )
}

/** A Warm-up Set has no [number]. */
@Composable
private fun FinishedSet(
    number: Int?,
    set: WorkoutSet,
    exercise: Exercise,
    unit: WeightUnit?,
    modifier: Modifier
) {
    val columns = exercise.columns.filter { set[it] != null }
    val quiet = SpanStyle(MaterialTheme.colorScheme.onSurfaceVariant)
    val plain = SpanStyle()
    val texts = listOf(
        set.label to quiet,
        set.text(columns, unit) to if (set.warmUp) quiet else plain,
        (if (set.warmUp) "W" else "") to quiet,
        set.note to quiet
    ).filter { (text) -> text.isNotEmpty() }
    // An Exercise that is just done often has only its name
    if (texts.isEmpty()) return
    val spoken = spokenText(number, set, columns, exercise)
    Text(
        text = buildAnnotatedString {
            texts.forEachIndexed { index, (text, style) ->
                if (index > 0) append(" ")
                withStyle(style) { append(text) }
            }
        },
        modifier = modifier.semantics { contentDescription = spoken },
        style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum")
    )
}

@Composable
private fun spokenText(
    number: Int?,
    set: WorkoutSet,
    columns: List<ValueColumn>,
    exercise: Exercise
): String {
    val numbers = columns.groupBy { it.parts }.values.map { columnsOfPart ->
        val ofPart = columnsOfPart.map { set.spokenText(it) }.joinToString(", ")
        ofPart(exercise.partNameOf(columnsOfPart.first()), ofPart)
    }
    val all = (listOf(set.label) + numbers + set.note).filter { it.isNotEmpty() }.joinToString(", ")
    return when {
        all.isEmpty() -> setName(number)
        number == null -> stringResource(R.string.logging_of_warm_up, all)
        else -> stringResource(R.string.reading_set_spoken, number, all)
    }
}

/** Such as `47.5 × 5`, `8.5 km/h · 12 min · 4%`, or `9 × 11 / 12` with a Shared Weight. */
@Composable
private fun WorkoutSet.text(columns: List<ValueColumn>, unitOfWeights: WeightUnit?): String {
    val texts = columns.associateWith { text(it, unitOfWeights, isAlone = columns.size == 1) }
    val (shared, own) = columns.partition { it.parts.size > 1 }
    val parts = own.groupBy { it.parts }.values.joinToString(" / ") { columnsOfPart ->
        val hasWeight = columnsOfPart.first().type == ValueType.Weight
        columnsOfPart.joinToString(if (hasWeight) " × " else " · ") { texts.getValue(it) }
    }
    return (shared.map(texts::getValue) + parts).joinToString(" × ")
}

/** Next to other numbers, one without a unit is reps. */
@Composable
private fun WorkoutSet.text(
    column: ValueColumn,
    unitOfWeights: WeightUnit?,
    isAlone: Boolean
): String {
    val number = this[column] ?: return ""
    val text = column.type.textOf(number)
    val unit = unitOf(column)
    return when (column.type) {
        ValueType.Weight -> if (unit == unitOfWeights) text else "$text ${unit?.symbol}"
        ValueType.Reps -> if (isAlone) repsText(number) else text
        ValueType.Seconds -> stringResource(R.string.reading_seconds, text)
        ValueType.Minutes -> stringResource(R.string.reading_minutes, text)
        ValueType.Speed -> "$text ${stringResource(R.string.logging_speed)}"
        ValueType.Incline -> "$text%"
    } + column.type.minutesAndSeconds(number)?.let { " (${it.text})" }.orEmpty()
}

@Composable
private fun WorkoutSet.spokenText(column: ValueColumn): String {
    val number = this[column] ?: return ""
    val text = column.type.textOf(number)
    return when (column.type) {
        ValueType.Weight -> "$text ${unitOf(column)?.let { stringResource(it.spokenName) }}"

        ValueType.Reps -> repsText(number)

        ValueType.Seconds, ValueType.Minutes ->
            MinutesAndSeconds(number / 60, number % 60).spokenText()

        ValueType.Speed -> stringResource(R.string.reading_speed_spoken, text)

        ValueType.Incline -> stringResource(R.string.reading_incline_spoken, text)
    }
}

@Composable
private fun repsText(reps: Int) = pluralStringResource(R.plurals.reading_reps, reps, reps)
