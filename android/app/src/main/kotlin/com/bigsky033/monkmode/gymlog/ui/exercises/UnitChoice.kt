package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.ui.Choice

/** The Default Unit. */
@Composable
fun UnitChoice(selected: WeightUnit, onSelect: (WeightUnit) -> Unit) = Choice(
    label = stringResource(R.string.create_exercise_unit),
    options = WeightUnit.entries,
    selected = selected,
    text = { it.symbol },
    onSelect = onSelect
)
