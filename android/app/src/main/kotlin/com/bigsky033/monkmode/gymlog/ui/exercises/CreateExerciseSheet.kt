package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.ui.Choice
import com.bigsky033.monkmode.gymlog.ui.MainButton
import com.bigsky033.monkmode.gymlog.ui.Sheet
import com.bigsky033.monkmode.gymlog.ui.rememberTextInput

/**
 * Creates an Exercise, starting with [name]. If a hidden one has the name, [onCreated] can also get that one, shown
 * again. Any screen can show the sheet on top of itself.
 */
@Composable
fun CreateExerciseSheet(name: String, onCreated: (Exercise) -> Unit, onClose: () -> Unit) {
    Sheet(stringResource(R.string.create_exercise), onClose, hasTypedText = true) {
        val viewModel =
            hiltViewModel<CreateExerciseViewModel, CreateExerciseViewModel.Factory> {
                it.create(name)
            }
        val state by viewModel.state.collectAsStateWithLifecycle()

        LaunchedEffect(state.created) {
            if (state.created != null) {
                slideOut {
                    val created = viewModel.handOver()
                    if (created != null) onCreated(created) else onClose()
                }
            }
        }
        Form(state, viewModel)
    }
}

@Composable
private fun Form(state: CreateExerciseState, viewModel: CreateExerciseViewModel) {
    val refused = remember { BringIntoViewRequester() }
    // Below the Parts of a Superset, the user would not see why nothing happens
    LaunchedEffect(state.refusals) { if (state.refusals > 0) refused.bringIntoView() }
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        NameInput(
            text = rememberTextInput(state.name, onChange = viewModel::changeName),
            label = stringResource(R.string.create_exercise_name),
            takenBy = state.nameTakenBy,
            onShowAgain = viewModel::showAgain,
            modifier = Modifier.refusedName(refused, state.nameTakenBy != null)
        )
        Choice(
            label = stringResource(R.string.create_exercise_type),
            options = ExerciseType.entries + null,
            selected = state.type,
            text = { stringResource(it?.label ?: R.string.exercise_type_superset) },
            onSelect = viewModel::changeType
        )
        if (state.type == null) {
            SupersetInput(
                superset = state.superset,
                partWithTakenName = state.partWithTakenName,
                refused = refused,
                onChange = viewModel::changeSuperset
            )
        } else if (state.type.hasWeight) {
            UnitChoice(state.unit, viewModel::changeUnit)
        }
        MainButton(
            text = stringResource(R.string.create_exercise_create),
            onClick = viewModel::create,
            enabled = state.canCreate
        )
    }
}
