package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.ExerciseUse
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.defaultUnitOf
import com.bigsky033.monkmode.gymlog.domain.hasTag
import com.bigsky033.monkmode.gymlog.domain.isSuperset
import com.bigsky033.monkmode.gymlog.domain.partNameOf
import com.bigsky033.monkmode.gymlog.ui.ChipShape
import com.bigsky033.monkmode.gymlog.ui.Choice
import com.bigsky033.monkmode.gymlog.ui.MainButton
import com.bigsky033.monkmode.gymlog.ui.OptionChip
import com.bigsky033.monkmode.gymlog.ui.ScreenTitle
import com.bigsky033.monkmode.gymlog.ui.TextInput
import com.bigsky033.monkmode.gymlog.ui.hasJustChanged
import com.bigsky033.monkmode.gymlog.ui.hasKeyboardJustClosed
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps
import com.bigsky033.monkmode.gymlog.ui.rememberTextInput

/** The page of one Exercise. It closes when there is no such Exercise any more, or when it is now part of another one. */
@Composable
fun ExerciseScreen(
    id: String,
    onHistory: () -> Unit,
    onMerged: (into: String) -> Unit,
    onBack: () -> Unit,
    viewModel: ExerciseViewModel =
        hiltViewModel<ExerciseViewModel, ExerciseViewModel.Factory> { it.create(id) }
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shown = state as? ExerciseState.Shown
    var typing by rememberSaveable { mutableStateOf<ExerciseText?>(null) }
    var isMerging by rememberSaveable { mutableStateOf(false) }
    val refusal by viewModel.refusal.collectAsStateWithLifecycle()

    LifecycleStartEffect(viewModel) { onStopOrDispose { viewModel.leave() } }
    if (state == ExerciseState.Deleted) LaunchedEffect(Unit) { onBack() }
    (state as? ExerciseState.Merged)?.let { LaunchedEffect(Unit) { onMerged(it.into) } }
    Column {
        ScreenTitle(shown?.exercise?.name.orEmpty(), onBack) {
            if (shown != null) RenameButton(onClick = { typing = ExerciseText.Name })
        }
        if (shown != null) {
            Page(
                state = shown,
                viewModel = viewModel,
                onHistory = onHistory,
                onType = { typing = it },
                onMerge = { isMerging = true }
            )
        }
    }
    typing?.let { kind ->
        if (shown != null) {
            ExerciseTextSheet(shown.exercise, kind, onClose = { typing = null })
        }
    }
    if (isMerging && shown != null) {
        MergeExerciseSheet(
            removed = shown.exercise,
            onMerge = { viewModel.merge(it.id) },
            onClose = { isMerging = false }
        )
    }
    refusal?.let {
        if (shown != null) MergeRefusedDialog(it, shown.exercise, viewModel::closeRefusal)
    }
}

@Composable
private fun RenameButton(onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(painterResource(R.drawable.edit), stringResource(R.string.exercise_rename))
    }
}

@Composable
private fun Page(
    state: ExerciseState.Shown,
    viewModel: ExerciseViewModel,
    onHistory: () -> Unit,
    onType: (ExerciseText) -> Unit,
    onMerge: () -> Unit
) {
    val exercise = state.exercise
    val hasSomethingMoved = hasJustChanged(exercise.aliases to exercise.hidden)
    Column(
        modifier = Modifier
            .ignoreTaps(hasKeyboardJustClosed() || hasSomethingMoved)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        MainButton(
            text = stringResource(R.string.history_see),
            onClick = onHistory
        )
        ExerciseTypes(state, viewModel)
        Section(stringResource(R.string.exercise_aliases)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                exercise.aliases.forEach { Alias(it, onRemove = { viewModel.removeAlias(it) }) }
                AddButton(
                    text = stringResource(R.string.exercise_add_alias),
                    onClick = { onType(ExerciseText.Alias) }
                )
            }
        }
        Section(stringResource(R.string.exercise_tags)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.tags.forEach { tag ->
                    val isOn = exercise.hasTag(tag)
                    OptionChip(tag, isOn, onClick = { viewModel.setTag(tag, !isOn) })
                }
                AddButton(
                    text = stringResource(R.string.exercise_new_tag),
                    onClick = { onType(ExerciseText.Tag) }
                )
            }
        }
        exercise.columns.forEach { column ->
            exercise.defaultUnitOf(column)?.let { unit ->
                UnitChoice(
                    selected = unit,
                    onSelect = { viewModel.changeUnit(column, it) },
                    partName = exercise.partNameOf(column)
                )
            }
        }
        TextInput(
            text = rememberTextInput(state.fixedNote, onChange = viewModel::changeFixedNote),
            label = stringResource(R.string.exercise_fixed_note),
            isLong = true
        )
        LastButton(
            text = stringResource(R.string.exercise_merge),
            explanation = stringResource(R.string.exercise_merge_text),
            onClick = onMerge
        )
        if (state.canBeDeleted) Delete(exercise.name, viewModel::delete)
        if (exercise.hidden) {
            LastButton(
                text = stringResource(R.string.exercise_show_again),
                explanation = stringResource(R.string.exercise_hidden_text),
                onClick = { viewModel.setHidden(false) }
            )
        } else if (!state.canBeDeleted) {
            LastButton(
                text = stringResource(R.string.exercise_hide),
                explanation = stringResource(R.string.exercise_hide_text),
                onClick = { viewModel.setHidden(true) }
            )
        }
    }
}

@Composable
private fun ExerciseTypes(state: ExerciseState.Shown, viewModel: ExerciseViewModel) {
    val label = stringResource(R.string.create_exercise_type)
    if (state.types.isEmpty()) {
        val isSuperset = state.exercise.isSuperset
        Section(label) {
            Text(state.exercise.typeText())
            if (!isSuperset) Explanation(stringResource(R.string.exercise_type_fixed))
        }
        if (isSuperset) Parts(state.exercise)
        return
    }
    var withWeight by rememberSaveable { mutableStateOf<ExerciseType?>(null) }
    val type = state.exercise.parts.single().type
    Column {
        Choice(
            label = label,
            options = state.types,
            selected = type,
            text = { stringResource(it.label) },
            onSelect = {
                when {
                    it == type -> Unit
                    state.isInWorkout -> withWeight = it
                    else -> viewModel.changeType(it)
                }
            }
        )
        if (state.isInWorkout) Explanation(stringResource(R.string.exercise_type_only_weight))
    }
    withWeight?.let { newType ->
        RecordWeightDialog(
            onConfirm = { viewModel.changeType(newType, it) },
            onClose = { withWeight = null }
        )
    }
}

/** They can only be chosen when the Superset is created. */
@Composable
private fun Parts(superset: Exercise) {
    Section(stringResource(R.string.exercise_parts)) {
        superset.parts.forEach { Text(it.name + " · " + stringResource(it.type.label)) }
        if (superset.sharedWeight) Text(stringResource(R.string.create_exercise_same_weight))
        Explanation(stringResource(R.string.exercise_parts_fixed))
    }
}

@Composable
private fun Section(label: String, content: @Composable () -> Unit) {
    Column {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        content()
    }
}

/** Only the button removes it. A tap on the name does nothing, because nothing asks before the Alias is gone. */
@Composable
private fun Alias(alias: String, onRemove: () -> Unit) {
    Box(contentAlignment = Alignment.CenterEnd) {
        Text(
            text = alias,
            modifier = Modifier
                // As high as a chip, inside the height of the button
                .padding(vertical = 8.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, ChipShape)
                .heightIn(min = FilterChipDefaults.Height)
                .padding(start = 16.dp, top = 6.dp, end = 48.dp, bottom = 6.dp),
            style = MaterialTheme.typography.labelLarge
        )
        IconButton(onRemove, Modifier.size(48.dp)) {
            Icon(
                painter = painterResource(R.drawable.close),
                contentDescription = stringResource(R.string.exercise_remove_alias, alias),
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun Delete(name: String, onDelete: () -> Unit) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    LastButton(
        text = stringResource(R.string.exercise_delete),
        explanation = stringResource(R.string.exercise_delete_text),
        onClick = { isAsking = true }
    )
    if (isAsking) {
        DeleteExerciseDialog(
            name = name,
            use = ExerciseUse(),
            onConfirm = {
                isAsking = false
                onDelete()
            },
            onClose = { isAsking = false }
        )
    }
}

/** For the end of the page, with a word on what it leads to. */
@Composable
private fun LastButton(text: String, explanation: String, onClick: () -> Unit) {
    Column {
        OutlinedButton(onClick) { Text(text) }
        Explanation(explanation)
    }
}

@Composable
private fun Explanation(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium
    )
}

@Composable
private fun AddButton(text: String, onClick: () -> Unit) {
    TextButton(onClick) { Text("+ $text") }
}
