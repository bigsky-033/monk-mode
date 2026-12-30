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
import com.bigsky033.monkmode.gymlog.data.ExportFailure

/**
 * Says that an export has failed. A slow place, such as a server, can take a while, and the user may have gone to
 * another screen by then.
 */
@Composable
fun ExportFailedDialog(viewModel: ExportFailedViewModel = hiltViewModel()) {
    // Starts with nothing, so that the dialog opens after a sheet that comes back with the screen, and not below it
    val shown by viewModel.failure.collectAsStateWithLifecycle(initialValue = null)
    val failure = shown ?: return

    AlertDialog(
        onDismissRequest = { viewModel.close(failure) },
        confirmButton = {
            TextButton(onClick = { viewModel.close(failure) }) { Text(stringResource(R.string.ok)) }
        },
        title = { Text(stringResource(R.string.export_failed)) },
        text = {
            Text(
                stringResource(
                    when (failure) {
                        ExportFailure.NotMade -> R.string.export_not_made
                        ExportFailure.EmptyFileLeft -> R.string.export_empty_file_left
                        ExportFailure.NoFileDialog -> R.string.export_no_file_dialog
                        ExportFailure.NotSaved -> R.string.export_not_saved
                        ExportFailure.ReplacedFileLost -> R.string.export_replaced_file_lost
                        ExportFailure.BrokenFileLeft -> R.string.export_broken_file_left
                        ExportFailure.Interrupted -> R.string.export_interrupted
                        ExportFailure.NotShared -> R.string.export_not_shared
                    }
                )
            )
        },
        // Quick taps on the screen below must not close it unread
        properties = DialogProperties(dismissOnClickOutside = false)
    )
}
