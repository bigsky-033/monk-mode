package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.ui.Choice

/** The Default Unit, with the [partName] when a Superset has several. */
@Composable
fun UnitChoice(selected: WeightUnit, onSelect: (WeightUnit) -> Unit, partName: String? = null) =
    Choice(
        label = if (partName == null) {
            stringResource(R.string.create_exercise_unit)
        } else {
            stringResource(R.string.exercise_unit_of_part, partName)
        },
        options = WeightUnit.entries,
        selected = selected,
        text = { it.symbol },
        onSelect = onSelect
    )
