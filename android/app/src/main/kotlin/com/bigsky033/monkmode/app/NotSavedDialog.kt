package com.bigsky033.monkmode.app

import android.util.Log
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R

/** Says that something was not saved. It covers every screen and sheet, so none of them needs its own message. */
@Composable
fun NotSavedDialog(viewModel: NotSavedViewModel = hiltViewModel()) {
    val shown by viewModel.failure.collectAsStateWithLifecycle()
    val failure = shown ?: return

    LaunchedEffect(failure) { Log.e("MonkMode", "Not saved", failure) }
    AlertDialog(
        onDismissRequest = { viewModel.close(failure) },
        confirmButton = {
            TextButton(onClick = { viewModel.close(failure) }) { Text(stringResource(R.string.ok)) }
        },
        title = { Text(stringResource(R.string.not_saved)) },
        text = { Text(stringResource(R.string.not_saved_text)) },
        // Quick taps on the screen below must not close it unread
        properties = DialogProperties(dismissOnClickOutside = false)
    )
}
