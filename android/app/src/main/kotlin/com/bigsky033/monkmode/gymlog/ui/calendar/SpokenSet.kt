package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.MinutesAndSeconds
import com.bigsky033.monkmode.gymlog.domain.ValueColumn
import com.bigsky033.monkmode.gymlog.domain.ValueType
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.get
import com.bigsky033.monkmode.gymlog.domain.partNameOf
import com.bigsky033.monkmode.gymlog.domain.unitOf
import com.bigsky033.monkmode.gymlog.ui.spokenName

/** What a screen reader says for the numbers of a [set], one text for each Part. It leaves out what is empty. */
@Composable
fun spokenNumbers(set: WorkoutSet, exercise: Exercise): List<String> =
    exercise.columns.filter { set[it] != null }.groupBy { it.parts }.values.map { columnsOfPart ->
        val ofPart = columnsOfPart.map { set.spokenText(it) }.joinToString(", ")
        ofPart(exercise.partNameOf(columnsOfPart.first()), ofPart)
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
fun repsText(reps: Int): String = pluralStringResource(R.plurals.reading_reps, reps, reps)
