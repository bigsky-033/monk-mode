package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.ui.Choice
import com.bigsky033.monkmode.gymlog.ui.TextInput
import com.bigsky033.monkmode.gymlog.ui.rememberTextInput
import kotlinx.coroutines.launch

/** Creates an Exercise, starting with [name]. Any screen can show it on top of itself. */
@Composable
fun CreateExerciseSheet(name: String, onCreated: () -> Unit, onClose: () -> Unit) {
    // Its own ViewModel and saved state, so that the next sheet starts anew. Without the provider, Android would
    // save only the ViewModels of the screen below, and silently not this one.
    rememberSaveableStateHolder().SaveableStateProvider("sheet") {
        val viewModel = hiltViewModel<CreateExerciseViewModel, CreateExerciseViewModel.Factory>(
            rememberViewModelStoreOwner()
        ) { it.create(name) }
        Sheet(viewModel, onCreated, onClose)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(viewModel: CreateExerciseViewModel, onCreated: () -> Unit, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sheet = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        // Never half open
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.isCreated) {
        if (state.isCreated) {
            try {
                sheet.hide()
            } finally {
                // Also when the user touches the sheet meanwhile, which cancels hide()
                onCreated()
            }
        }
    }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet, dragHandle = null) {
        Header(
            onClose = {
                scope.launch {
                    sheet.hide()
                    onClose()
                }
            }
        )
        Form(state, viewModel)
    }
}

@Composable
private fun Header(onClose: () -> Unit) {
    Row(
        modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.create_exercise),
            modifier = Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        IconButton(onClick = onClose) {
            Icon(painterResource(R.drawable.close), stringResource(R.string.close))
        }
    }
}

@Composable
private fun Form(state: CreateExerciseState, viewModel: CreateExerciseViewModel) {
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextInput(
            text = rememberTextInput(state.name, viewModel::changeName),
            label = stringResource(R.string.create_exercise_name),
            error = state.nameTakenBy?.let {
                stringResource(R.string.create_exercise_name_taken, it.name)
            }
        )
        Choice(
            label = stringResource(R.string.create_exercise_type),
            options = ExerciseType.entries,
            selected = state.type,
            text = { stringResource(it.label) },
            onSelect = viewModel::changeType
        )
        if (state.type.hasWeight) {
            Choice(
                label = stringResource(R.string.create_exercise_unit),
                options = WeightUnit.entries,
                selected = state.unit,
                text = { it.symbol },
                onSelect = viewModel::changeUnit
            )
        }
        Button(
            onClick = viewModel::create,
            modifier = Modifier.fillMaxWidth(),
            enabled = state.canCreate
        ) {
            Text(stringResource(R.string.create_exercise_create))
        }
    }
}
