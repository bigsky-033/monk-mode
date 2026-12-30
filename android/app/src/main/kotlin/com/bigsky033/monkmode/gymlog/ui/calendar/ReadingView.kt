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
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.MinutesAndSeconds
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.ValueType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.minutesAndSeconds
import com.bigsky033.monkmode.gymlog.ui.spaceForMessage
import com.bigsky033.monkmode.gymlog.ui.spokenName

/** The [entries] of a finished Workout. It shows only what was done. */
@Composable
fun ReadingView(entries: List<EntryState>, onEdit: () -> Unit, onDelete: () -> Unit) {
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = spaceForMessage())
    ) {
        entries.forEach { FinishedEntry(it) }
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
    val sets = state.entry.sets
    // Next to the name, so that only a weight in another unit has to show its own
    val unit = sets.flatMap { it.values }.lastOrNull { it.weight != null }?.unit
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        ExerciseName(state.exercise.name, unit)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            sets.forEachIndexed { index, set ->
                // Korean letters are higher than numbers
                FinishedSet(index + 1, set, state.exercise, unit, Modifier.alignByBaseline())
            }
        }
    }
    HorizontalDivider()
}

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

@Composable
private fun FinishedSet(
    number: Int,
    set: WorkoutSet,
    exercise: Exercise,
    unit: WeightUnit?,
    modifier: Modifier
) {
    val parts = exercise.parts.zip(set.values)
    val texts = parts.map { (part, values) -> values.text(part.type, unit) }
    // An Exercise that is just done has only its name
    if (texts.all { it.isEmpty() }) return
    val spoken = stringResource(
        R.string.reading_set_spoken,
        number,
        parts.map { (part, values) -> values.spokenText(part.type) }.joinToString(", ")
    )
    Text(
        text = texts.joinToString(" / "),
        modifier = modifier.semantics { contentDescription = spoken },
        style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum")
    )
}

/** Such as `47.5 × 5` or `9 km/h · 12 min · 4%`. An empty value is left out. */
@Composable
private fun PartValues.text(type: ExerciseType, unitOfEntry: WeightUnit?): String {
    val hasWeight = type.hasWeight && weight != null
    return type.values.mapNotNull { valueType ->
        val number = this[valueType] ?: return@mapNotNull null
        val text = valueType.textOf(number)
        when (valueType) {
            ValueType.Weight -> if (unit == unitOfEntry) text else "$text ${unit?.symbol}"
            ValueType.Reps -> if (hasWeight) text else repsText(number)
            ValueType.Seconds -> stringResource(R.string.reading_seconds, text)
            ValueType.Minutes -> stringResource(R.string.reading_minutes, text)
            ValueType.Speed -> "$text ${stringResource(R.string.logging_speed)}"
            ValueType.Incline -> "$text%"
        } + valueType.minutesAndSeconds(number)?.let { " (${it.text})" }.orEmpty()
    }.joinToString(if (hasWeight) " × " else " · ")
}

@Composable
private fun PartValues.spokenText(type: ExerciseType): String = type.values.mapNotNull {
    val number = this[it] ?: return@mapNotNull null
    val text = it.textOf(number)
    when (it) {
        ValueType.Weight -> "$text ${unit?.let { unit -> stringResource(unit.spokenName) }}"

        ValueType.Reps -> repsText(number)

        ValueType.Seconds, ValueType.Minutes ->
            MinutesAndSeconds(number / 60, number % 60).spokenText()

        ValueType.Speed -> stringResource(R.string.reading_speed_spoken, text)

        ValueType.Incline -> stringResource(R.string.reading_incline_spoken, text)
    }
}.joinToString(", ")

@Composable
private fun repsText(reps: Int) = pluralStringResource(R.plurals.reading_reps, reps, reps)
