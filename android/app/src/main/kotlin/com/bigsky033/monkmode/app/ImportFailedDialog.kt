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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.ImportFailure
import com.bigsky033.monkmode.gymlog.data.ImportProblem
import com.bigsky033.monkmode.gymlog.data.Replacement
import com.bigsky033.monkmode.gymlog.domain.BackupProblem
import com.bigsky033.monkmode.gymlog.ui.hasJustOpened
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps

/** Says why an import did not happen, and that everything is as before. */
@Composable
fun ImportFailedDialog(failure: ImportFailure, onClose: () -> Unit) {
    val isRestore = failure.replacement == Replacement.Restore
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.ok)) } },
        // It opens where the question was. A double tap there must not close this unread.
        modifier = Modifier.ignoreTaps(hasJustOpened()),
        title = {
            Text(
                stringResource(
                    if (isRestore) R.string.import_restore_failed else R.string.import_failed
                )
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(stringResource(failure.problem.text(isRestore)))
                Text(stringResource(R.string.import_nothing_changed))
            }
        },
        properties = DialogProperties(dismissOnClickOutside = false)
    )
}

@StringRes
private fun ImportProblem.text(isRestore: Boolean) = when (this) {
    // The user has not chosen a file, so its details would only confuse
    is ImportProblem.Refused if isRestore -> R.string.import_before_not_read

    is ImportProblem.Refused -> reason.text

    ImportProblem.NoFileDialog -> R.string.import_no_file_dialog

    ImportProblem.NotRead if isRestore -> R.string.import_before_not_read

    ImportProblem.NotRead -> R.string.import_not_read

    ImportProblem.LogNotRead -> R.string.import_log_not_read

    ImportProblem.TooLarge -> R.string.import_too_large

    ImportProblem.NotKept -> R.string.import_not_kept

    ImportProblem.NotReplaced -> R.string.import_not_replaced

    ImportProblem.Interrupted -> R.string.import_interrupted
}

private val BackupProblem.text
    @StringRes get() = when (this) {
        BackupProblem.Empty -> R.string.import_empty
        BackupProblem.NotABackup -> R.string.import_no_backup
        BackupProblem.NewerVersion -> R.string.import_newer_version
        BackupProblem.Damaged -> R.string.import_damaged
        BackupProblem.UnknownType -> R.string.import_unknown_type
        BackupProblem.MissingExercise -> R.string.import_missing_exercise
        BackupProblem.DuplicateName -> R.string.import_duplicate_name
        BackupProblem.MissingName -> R.string.import_missing_name
        BackupProblem.DuplicateDate -> R.string.import_duplicate_date
        BackupProblem.WrongDate -> R.string.import_wrong_date
        BackupProblem.WrongValues -> R.string.import_wrong_values
        BackupProblem.DifferentWeights -> R.string.import_different_weights
        BackupProblem.NoTargetSets -> R.string.import_no_target_sets
        BackupProblem.NegativeNumber -> R.string.import_negative_number
        BackupProblem.WrongNumber -> R.string.import_wrong_number
    }
