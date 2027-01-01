package com.bigsky033.monkmode.gymlog.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.Language
import com.bigsky033.monkmode.gymlog.data.Theme
import com.bigsky033.monkmode.gymlog.ui.ChoiceOptions
import com.bigsky033.monkmode.gymlog.ui.MessageBar
import com.bigsky033.monkmode.gymlog.ui.ScreenTitle
import com.bigsky033.monkmode.gymlog.ui.hasJustChanged
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps
import com.bigsky033.monkmode.gymlog.ui.spaceForMessage

@Composable
fun SettingsScreen(
    onOpenLicenses: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    backupViewModel: BackupViewModel = hiltViewModel(),
    automaticBackupViewModel: AutomaticBackupViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val backup by backupViewModel.state.collectAsStateWithLifecycle()
    val automaticBackup by automaticBackupViewModel.status.collectAsStateWithLifecycle()
    // Without the button in that row, the ones below move up, to where the second tap of a double tap lands. The key is for
    // the moment when the settings are read, because then nobody has tapped yet.
    val hasMoved = key(automaticBackup == null) { hasJustChanged(automaticBackup?.folder == null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.readLanguage() }
    var isTableOpen by rememberSaveable { mutableStateOf(false) }
    if (isTableOpen) TableExportSheet(onClose = { isTableOpen = false })

    Box(Modifier.fillMaxSize()) {
        Column {
            ScreenTitle(stringResource(R.string.tab_settings))
            Column(
                Modifier
                    .ignoreTaps(hasMoved)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp + spaceForMessage())
            ) {
                ChoiceRow(
                    label = stringResource(R.string.settings_language),
                    options = Language.entries,
                    selected = state.language,
                    text = { stringResource(it.label) },
                    onSelect = viewModel::changeLanguage
                )
                ChoiceRow(
                    label = stringResource(R.string.settings_theme),
                    options = Theme.entries,
                    selected = state.theme,
                    text = { stringResource(it.label) },
                    onSelect = viewModel::changeTheme
                )
                BackupRow(backupViewModel.export)
                AutomaticBackupRow(automaticBackup, automaticBackupViewModel)
                ImportRows(backup.previousData, backupViewModel)
                LinkRow(
                    label = stringResource(R.string.table),
                    onClick = { isTableOpen = true },
                    description = stringResource(R.string.table_text)
                )
                LinkRow(stringResource(R.string.licenses), onOpenLicenses)
            }
        }
        MessageBar(
            message = backup.message,
            onUndo = {},
            onTimeout = backupViewModel::closeMessage,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

/** The options are next to the label if they all fit there, and below it if not. */
@Composable
private fun <T> ChoiceRow(
    label: String,
    options: List<T>,
    selected: T?,
    text: @Composable (T) -> String,
    onSelect: (T) -> Unit
) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(vertical = 6.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.padding(end = 16.dp), fontWeight = FontWeight.SemiBold)
        // As wide as all options in one line, so that they never wrap next to the label
        ChoiceOptions(options, selected, text, onSelect, Modifier.width(IntrinsicSize.Max))
    }
    HorizontalDivider()
}
