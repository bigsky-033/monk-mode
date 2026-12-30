package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.ui.Choice
import com.bigsky033.monkmode.gymlog.ui.OptionChip
import com.bigsky033.monkmode.gymlog.ui.TextInput
import com.bigsky033.monkmode.gymlog.ui.rememberTextInput

/** Lets the sheet scroll to this name, but only while it is the one that [isTaken]. */
internal fun Modifier.refusedName(refused: BringIntoViewRequester, isTaken: Boolean): Modifier =
    if (isTaken) bringIntoViewRequester(refused) else this

/** The Parts of a new [superset]. The name of the [partWithTakenName] has to change first. */
@Composable
fun SupersetInput(
    superset: NewSuperset,
    partWithTakenName: NewPart?,
    refused: BringIntoViewRequester,
    onChange: ((NewSuperset) -> NewSuperset) -> Unit
) {
    val focus = LocalFocusManager.current

    // Another last Part changes a key of the keyboard, and with the focus still there, the keyboard would open again
    fun changeParts(change: (NewSuperset) -> NewSuperset) {
        focus.clearFocus()
        onChange(change)
    }
    superset.parts.forEachIndexed { index, part ->
        key(part.id) {
            HorizontalDivider()
            PartInput(
                number = index + 1,
                part = part,
                superset = superset,
                isNameTaken = part.id == partWithTakenName?.id,
                refused = refused,
                onChange = { change -> onChange { it.changePart(part.id, change) } },
                onRemove = { changeParts { it.removePart(part.id) } }
            )
        }
    }
    HorizontalDivider()
    TextButton(onClick = { changeParts(NewSuperset::addPart) }) {
        Text("+ " + stringResource(R.string.create_exercise_add_part))
    }
    if (superset.canShareWeight) {
        OptionChip(
            text = stringResource(R.string.create_exercise_same_weight),
            isSelected = superset.sharesWeight,
            onClick = { onChange { it.copy(wantsSharedWeight = !it.wantsSharedWeight) } }
        )
    }
    val sharedUnit = superset.sharedUnit
    if (superset.sharesWeight && sharedUnit != null) {
        UnitChoice(sharedUnit, onSelect = { unit -> onChange { it.changeSharedUnit(unit) } })
    }
}

@Composable
private fun PartInput(
    number: Int,
    part: NewPart,
    superset: NewSuperset,
    isNameTaken: Boolean,
    refused: BringIntoViewRequester,
    onChange: ((NewPart) -> NewPart) -> Unit,
    onRemove: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextInput(
                text = rememberTextInput(part.name, onChange = { name ->
                    onChange { it.copy(name = name) }
                }),
                label = stringResource(R.string.create_exercise_part_name, number),
                modifier = Modifier.weight(1f).refusedName(refused, isNameTaken),
                error = stringResource(R.string.create_exercise_part_name_taken)
                    .takeIf { isNameTaken },
                imeAction = if (part == superset.parts.last()) ImeAction.Done else ImeAction.Next
            )
            if (superset.parts.size > 2) {
                IconButton(onRemove, Modifier.size(48.dp)) {
                    Icon(
                        painterResource(R.drawable.close),
                        stringResource(R.string.create_exercise_remove_part, number)
                    )
                }
            }
        }
        Choice(
            label = stringResource(R.string.create_exercise_type),
            options = ExerciseType.entries,
            selected = part.type,
            text = { stringResource(it.label) },
            onSelect = { type -> onChange { it.copy(type = type) } }
        )
        if (part.type.hasWeight && !superset.sharesWeight) {
            UnitChoice(part.unit, onSelect = { unit -> onChange { it.copy(unit = unit) } })
        }
    }
}
