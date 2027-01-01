package com.bigsky033.monkmode.app

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R

/** Says that a screen could not read the gym log. It can be empty or out of date then, and cannot say so itself. */
@Composable
fun NotReadDialog(viewModel: NotReadViewModel = hiltViewModel()) {
    // Starts with nothing, so that the dialog opens after a sheet that comes back with the screen, and not below it
    val isNews by viewModel.isNews.collectAsStateWithLifecycle(initialValue = false)
    if (!isNews) return

    AlertDialog(
        onDismissRequest = viewModel::close,
        confirmButton = {
            TextButton(onClick = viewModel::close) { Text(stringResource(R.string.ok)) }
        },
        text = { Text(stringResource(R.string.log_not_read)) },
        // Quick taps on the screen below must not close it unread
        properties = DialogProperties(dismissOnClickOutside = false)
    )
}
