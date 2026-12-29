package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.ui.Choice

/** Asks before an Exercise with reps only gets a weight, because there is no way back once a Workout uses it. */
@Composable
fun RecordWeightDialog(onConfirm: (WeightUnit) -> Unit, onClose: () -> Unit) {
    var unit by rememberSaveable { mutableStateOf(WeightUnit.Kg) }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = {
                onClose()
                onConfirm(unit)
            }) { Text(stringResource(R.string.exercise_change)) }
        },
        dismissButton = {
            TextButton(onClose) { Text(stringResource(R.string.cancel)) }
        },
        title = { Text(stringResource(R.string.exercise_record_weight)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(stringResource(R.string.exercise_record_weight_text))
                Choice(
                    label = stringResource(R.string.create_exercise_unit),
                    options = WeightUnit.entries,
                    selected = unit,
                    text = { it.symbol },
                    onSelect = { unit = it }
                )
            }
        }
    )
}
