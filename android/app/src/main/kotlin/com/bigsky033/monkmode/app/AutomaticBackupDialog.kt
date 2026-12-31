package com.bigsky033.monkmode.app

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.BackupTrouble
import com.bigsky033.monkmode.gymlog.ui.hasJustOpened
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps
import com.bigsky033.monkmode.gymlog.ui.settings.AutomaticBackupViewModel
import com.bigsky033.monkmode.gymlog.ui.settings.rememberFolderPicker

/**
 * Asks once for a folder for Automatic Backups, and says when one has failed. Whatever else the screen says, such as that a
 * Workout is finished, is still there afterwards.
 */
@Composable
fun AutomaticBackupDialog(viewModel: AutomaticBackupViewModel = hiltViewModel()) {
    val chooseFolder = rememberFolderPicker(viewModel)
    LifecycleStartEffect(viewModel) {
        viewModel.comeToFront()
        onStopOrDispose { }
    }
    // Both start with nothing, so that the dialog opens after a sheet that comes back with the screen, and not below it
    val isOffering by viewModel.isOffering.collectAsStateWithLifecycle(initialValue = false)
    val failure by viewModel.failure.collectAsStateWithLifecycle(initialValue = null)
    val trouble = failure
    if (isOffering) {
        FolderDialog(
            title = R.string.backup_offer,
            texts = listOf(
                R.string.backup_offer_text,
                R.string.backup_offer_folder,
                R.string.backup_offer_later
            ),
            close = R.string.backup_not_now,
            onChoose = chooseFolder,
            onClose = viewModel::close
        )
    } else if (trouble != null) {
        FolderDialog(
            title = R.string.backup_failed,
            texts = listOf(
                when (trouble) {
                    BackupTrouble.FolderLost -> R.string.backup_folder_lost
                    BackupTrouble.NotSaved -> R.string.backup_not_saved
                    BackupTrouble.NoFolderPicker -> R.string.backup_no_folder_picker
                }
            ),
            close = R.string.ok,
            onChoose = chooseFolder.takeIf { trouble != BackupTrouble.NoFolderPicker },
            onClose = viewModel::close
        )
    }
}

@Composable
private fun FolderDialog(
    @StringRes title: Int,
    texts: List<Int>,
    @StringRes close: Int,
    onChoose: (() -> Unit)?,
    onClose: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            if (onChoose != null) {
                TextButton(onChoose) { Text(stringResource(R.string.backup_choose_folder)) }
            }
        },
        // It opens right after a tap on Finish. The second one of a double tap must not answer it.
        modifier = Modifier.ignoreTaps(hasJustOpened()),
        dismissButton = { TextButton(onClose) { Text(stringResource(close)) } },
        title = { Text(stringResource(title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                texts.forEach { Text(stringResource(it)) }
            }
        },
        properties = DialogProperties(dismissOnClickOutside = false)
    )
}
