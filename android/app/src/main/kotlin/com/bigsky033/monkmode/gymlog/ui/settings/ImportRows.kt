package com.bigsky033.monkmode.gymlog.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.PreviousData
import com.bigsky033.monkmode.gymlog.data.Replacement
import com.bigsky033.monkmode.gymlog.ui.timeText

/** Every kind of file. Some apps do not know that a Backup is JSON, and Android would not let the user choose it. */
private val AnyFile = arrayOf("*/*")

private object OpenBackup : OpenDocument() {
    // Not for something that is only shown as a file, such as a document of a web app
    override fun createIntent(context: Context, input: Array<String>) =
        super.createIntent(context, input).addCategory(Intent.CATEGORY_OPENABLE)
}

/** Opens Android's file dialog for a Backup. With [previousData], there is also a row that brings it back. */
@Composable
fun ImportRows(previousData: PreviousData?, viewModel: BackupViewModel) {
    val fileDialog = rememberLauncherForActivityResult(OpenBackup, viewModel::import)
    LinkRow(
        label = stringResource(R.string.import_backup),
        onClick = {
            try {
                if (viewModel.startImport()) fileDialog.launch(AnyFile)
            } catch (_: ActivityNotFoundException) {
                viewModel.cannotChooseFile()
            }
        },
        description = stringResource(R.string.import_backup_text)
    )
    if (previousData == null) return
    val label = when (previousData.replacement) {
        Replacement.Import -> R.string.import_undo
        Replacement.Restore -> R.string.import_undo_restore
    }
    val time = timeText(previousData.time, R.string.import_time_pattern)
    LinkRow(
        label = stringResource(label),
        onClick = viewModel::restore,
        description = stringResource(R.string.import_as_of, time)
    )
}
