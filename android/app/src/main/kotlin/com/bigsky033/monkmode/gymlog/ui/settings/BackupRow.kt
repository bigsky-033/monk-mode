package com.bigsky033.monkmode.gymlog.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R

/** Saves or shares a Backup. */
@Composable
fun BackupRow(export: ExportByHand) = ExportRow(
    label = stringResource(R.string.backup),
    description = stringResource(R.string.backup_text),
    onSave = rememberFileDialog(export),
    onShare = export::share
)
