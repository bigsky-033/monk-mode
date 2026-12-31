package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.isTargetSetsInput
import com.bigsky033.monkmode.gymlog.ui.MenuButton
import com.bigsky033.monkmode.gymlog.ui.MessageBar
import com.bigsky033.monkmode.gymlog.ui.NoteInput
import com.bigsky033.monkmode.gymlog.ui.NumberInput
import com.bigsky033.monkmode.gymlog.ui.ScreenTitle
import com.bigsky033.monkmode.gymlog.ui.ScrollingPage
import com.bigsky033.monkmode.gymlog.ui.TextInput
import com.bigsky033.monkmode.gymlog.ui.exercises.PickExerciseSheet
import com.bigsky033.monkmode.gymlog.ui.hasKeyboardJustClosed
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps
import com.bigsky033.monkmode.gymlog.ui.isKeyboardOpen
import com.bigsky033.monkmode.gymlog.ui.rememberTextInput

/** The page of one Routine, which can be changed right here. It closes when there is no such Routine any more. */
@Composable
fun RoutineScreen(
    id: String,
    onBack: () -> Unit,
    viewModel: RoutineViewModel =
        hiltViewModel<RoutineViewModel, RoutineViewModel.Factory> { it.create(id) }
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shown = state as? RoutineState.Shown
    val activity = LocalActivity.current
    LifecycleResumeEffect(viewModel) {
        onPauseOrDispose {
            // When the phone is turned, Android only creates the screen again
            if (activity?.isChangingConfigurations != true) viewModel.leave()
        }
    }
    if (state == RoutineState.Deleted) LaunchedEffect(Unit) { onBack() }

    val message by viewModel.message.collectAsStateWithLifecycle()
    val isTyping = isKeyboardOpen()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Above the keyboard of a phone on its side, as in the Calendar
        val isOnlyForField = maxHeight < 200.dp && isTyping
        Column {
            if (!isOnlyForField) {
                ScreenTitle(shown?.name.orEmpty(), onBack) {
                    if (shown != null) RenameButton(viewModel::startRenaming)
                }
            }
            if (shown != null) Entries(shown.entries, viewModel)
        }
        MessageBar(
            message = message,
            onUndo = viewModel::undo,
            onTimeout = viewModel::closeMessage,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
    RoutineNameSheet(
        draft = viewModel.newName,
        title = stringResource(R.string.exercise_rename),
        button = stringResource(R.string.exercise_save),
        onSave = viewModel::rename
    )
}

@Composable
private fun RenameButton(onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(painterResource(R.drawable.edit), stringResource(R.string.exercise_rename))
    }
}

@Composable
private fun Entries(entries: List<RoutineEntryState>, viewModel: RoutineViewModel) {
    var isAdding by rememberSaveable { mutableStateOf(false) }
    var menuOf by rememberSaveable { mutableStateOf<String?>(null) }
    val line = with(LocalDensity.current) { 24.sp.toDp() }
    ScrollingPage(
        sides = 16.dp,
        modifier = Modifier.ignoreTaps(hasKeyboardJustClosed()).fillMaxSize(),
        fieldHeight = 40.dp + line,
        // After the Target come the note and the button for the next Exercise, each with a line of text
        spaceBelowField = 120.dp + line * 2
    ) {
        var isPageOnScreen by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { isPageOnScreen = true }
        entries.forEach {
            key(it.entry.id) {
                Entry(it, viewModel, isNew = isPageOnScreen, onMenu = { menuOf = it.entry.id })
            }
        }
        OutlinedButton(
            onClick = { isAdding = true },
            modifier = Modifier.padding(vertical = 16.dp).heightIn(min = 48.dp)
        ) {
            Text(stringResource(R.string.logging_add_exercise_button))
        }
    }
    if (isAdding) {
        PickExerciseSheet(
            title = stringResource(R.string.logging_add_exercise),
            onPick = viewModel::add,
            onClose = { isAdding = false }
        )
    }
    entries.find { it.entry.id == menuOf }?.let {
        RoutineEntryMenu(
            state = it,
            place = entries.indexOf(it) + 1,
            count = entries.size,
            viewModel = viewModel,
            onClose = { menuOf = null }
        )
    }
}

/** One that [isNew] on a page that was there already comes into view, together with the button for the next one. */
@Composable
private fun Entry(
    state: RoutineEntryState,
    viewModel: RoutineViewModel,
    isNew: Boolean,
    onMenu: () -> Unit
) {
    val id = state.entry.id
    val place = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) { if (isNew) place.bringIntoView() }
    Column(
        modifier = Modifier.bringIntoViewRequester(place).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = state.exercise.name,
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            MenuButton(state.exercise.name, onMenu)
        }
        Target(state, viewModel)
        NoteInput(
            note = state.entry.note,
            label = stringResource(R.string.logging_note),
            onChange = { viewModel.changeNote(id, it) }
        )
    }
    HorizontalDivider()
}

/** Such as `4 sets × 20–25`. */
@Composable
private fun Target(state: RoutineEntryState, viewModel: RoutineViewModel) {
    val id = state.entry.id
    // A text field has room above it for its name
    val belowName = Modifier.padding(top = with(LocalDensity.current) { 8.sp.toDp() })
    Row(
        // Both fields are as high as the higher one
        modifier = Modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NumberInput(
            text = rememberTextInput(
                savedText = state.entry.targetSets?.toString().orEmpty(),
                accepts = ::isTargetSetsInput,
                onChange = { viewModel.changeTargetSets(id, it) }
            ),
            label = stringResource(R.string.routine_target_sets),
            modifier = belowName.width(64.dp).fillMaxHeight(),
            isSuggestion = false
        )
        Text(
            text = stringResource(R.string.routine_sets_times),
            // The number has a label of its own
            modifier = belowName.clearAndSetSemantics { },
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextInput(
            text = rememberTextInput(
                savedText = state.entry.targetReps,
                onChange = { viewModel.changeTargetReps(id, it) }
            ),
            label = stringResource(R.string.routine_target_reps),
            modifier = Modifier.weight(1f)
        )
    }
}
