package com.bigsky033.monkmode.gymlog.ui.settings

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R

private const val JSON = "application/json"

/** Opens Android's file dialog or the share menu. Both also give their answer to a screen that Android has created again. */
@Composable
fun BackupRow(state: BackupState, viewModel: BackupViewModel) {
    val fileDialog = rememberLauncherForActivityResult(CreateDocument(JSON), viewModel::save)
    val shareMenu = rememberLauncherForActivityResult(StartActivityForResult()) {
        viewModel.shareMenuClosed()
    }
    LaunchedEffect(state.toShare) {
        val file = state.toShare ?: return@LaunchedEffect
        shareMenu.launch(shareMenuFor(file, JSON))
        viewModel.shareMenuOpened()
    }
    ExportRow(
        label = stringResource(R.string.backup),
        description = stringResource(R.string.backup_text),
        onSave = {
            try {
                viewModel.startSaving()?.let(fileDialog::launch)
            } catch (_: ActivityNotFoundException) {
                viewModel.cannotChoosePlace()
            }
        },
        onShare = viewModel::share
    )
}
