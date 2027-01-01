package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.ui.MainButton
import com.bigsky033.monkmode.gymlog.ui.Sheet
import com.bigsky033.monkmode.gymlog.ui.TextInput
import com.bigsky033.monkmode.gymlog.ui.rememberTextInput

/**
 * Asks for the name of a Routine, as long as the [draft] has one. The [button] does [onSave]. When that has worked, the
 * sheet closes and then calls [onSaved]. Until the answer is there, the user can neither type nor close it.
 *
 * A name that is only a [suggestion] is selected, so typing replaces it.
 */
@Composable
fun RoutineNameSheet(
    draft: RoutineNameDraft,
    title: String,
    button: String,
    onSave: () -> Unit,
    suggestion: String? = null,
    onSaved: (routineId: String) -> Unit = {}
) {
    val state = draft.state.collectAsStateWithLifecycle().value ?: return
    Sheet(title, onClose = draft::close, hasTypedText = true, canClose = state.canChange) {
        val field = remember { FocusRequester() }
        val text = rememberTextInput(
            savedText = state.text,
            // Asks the draft itself, because the next key can come before the screen knows of Save
            accepts = { draft.state.value?.canChange == true },
            onChange = draft::change
        )
        LaunchedEffect(Unit) {
            field.requestFocus()
            // The sheet can also come back with a name that the user has typed, such as after the phone was turned
            if (state.text == suggestion) text.selectToReplace()
        }
        LaunchedEffect(state.savedAs) {
            val id = state.savedAs ?: return@LaunchedEffect
            slideOut {
                draft.close()
                onSaved(id)
            }
        }
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextInput(
                text = text,
                label = stringResource(R.string.routine_name),
                modifier = Modifier.focusRequester(field),
                onDone = onSave
            )
            MainButton(button, onSave, enabled = state.canSave)
        }
    }
}
