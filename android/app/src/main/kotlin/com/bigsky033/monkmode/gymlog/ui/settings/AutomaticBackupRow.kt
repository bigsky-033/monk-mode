package com.bigsky033.monkmode.gymlog.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.BackupStatus
import com.bigsky033.monkmode.gymlog.ui.timeText
import java.time.ZoneId

/** Shows the folder, when the last Automatic Backup was saved, and what is wrong. A tap leads to another folder. */
@Composable
fun AutomaticBackupRow(viewModel: AutomaticBackupViewModel = hiltViewModel()) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    LinkRow(
        label = stringResource(R.string.backup_folder),
        onClick = rememberFolderPicker(viewModel),
        description = status?.let { description(it) },
        problem = status?.trouble?.let { stringResource(it.text) }
    )
}

@Composable
private fun description(status: BackupStatus): String {
    val folder = status.folder ?: return stringResource(R.string.backup_folder_none)
    val lastSaved = when (val time = status.lastSaved?.atZone(ZoneId.systemDefault())) {
        null -> stringResource(R.string.backup_never_saved)

        else -> stringResource(
            R.string.backup_last_saved,
            timeText(time, R.string.import_time_pattern)
        )
    }
    // Some providers have no name for a folder
    return listOf(folder.name, lastSaved).filter { it.isNotBlank() }.joinToString("\n")
}
