package com.bigsky033.monkmode.app

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.ImportStep
import com.bigsky033.monkmode.gymlog.data.Kept
import com.bigsky033.monkmode.gymlog.data.Replacement
import com.bigsky033.monkmode.gymlog.domain.BackupSummary
import com.bigsky033.monkmode.gymlog.ui.hasJustChanged
import com.bigsky033.monkmode.gymlog.ui.hasJustOpened
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps
import com.bigsky033.monkmode.gymlog.ui.timeText
import java.time.OffsetDateTime

/**
 * Covers the whole app while an import is going on, so that nobody changes the data that is about to be replaced. It also
 * asks the user, and says when it has failed.
 */
@Composable
fun ImportDialog(viewModel: ImportViewModel = hiltViewModel()) {
    val shown by viewModel.step.collectAsStateWithLifecycle()
    // Starts with nothing, so that the dialog opens after a sheet that comes back with the screen, and not below it
    val failed by viewModel.failure.collectAsStateWithLifecycle(initialValue = null)
    val step = shown
    val failure = failed
    if (step != null) {
        StepDialog(
            step,
            onReplace = viewModel::replace,
            onCancel = { viewModel.cancel(step) }
        )
    } else if (failure != null) {
        ImportFailedDialog(failure, onClose = { viewModel.close(failure) })
    }
}

/** One dialog for all steps. With a small file, two of them would only flicker. */
@Composable
private fun StepDialog(
    step: ImportStep,
    onReplace: (ImportStep.Asking) -> Unit,
    onCancel: () -> Unit
) {
    val hasJustOpened = hasJustOpened()
    val hasJustChanged = hasJustChanged(step)
    AlertDialog(
        // For Back. Once the data is being replaced, it does nothing.
        onDismissRequest = onCancel,
        confirmButton = {
            if (step is ImportStep.Asking) {
                TextButton(onClick = { onReplace(step) }) {
                    Text(stringResource(R.string.import_replace))
                }
            }
        },
        // The buttons come and go below the finger
        modifier = Modifier.ignoreTaps(hasJustOpened || hasJustChanged),
        dismissButton = {
            if (step !is ImportStep.Replacing) {
                TextButton(onCancel) { Text(stringResource(R.string.cancel)) }
            }
        },
        title = {
            Text(
                text = stringResource(
                    when (step) {
                        is ImportStep.Reading -> R.string.import_reading
                        is ImportStep.Asking -> R.string.import_question
                        is ImportStep.Replacing -> R.string.import_replacing
                    }
                ),
                // With a lot of data, the question comes only after a while. A screen reader says so.
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        },
        text = {
            if (step is ImportStep.Asking) {
                Question(step)
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        properties = DialogProperties(dismissOnClickOutside = false)
    )
}

@Composable
private fun Question(question: ImportStep.Asking) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Content(
            title = when (question.replacement) {
                Replacement.Import -> R.string.import_from_file
                Replacement.Restore -> R.string.import_from_before
            },
            content = question.new,
            time = question.madeAt
        )
        Content(R.string.import_in_app, question.now)
        when (question.kept) {
            Kept.Nothing -> Unit
            Kept.Now, Kept.NowInsteadOfOlder -> Text(stringResource(R.string.import_keeps_now))
            Kept.Older -> Text(stringResource(R.string.import_keeps_older))
        }
        val older = question.previousData
        // A restore puts it into the app
        if (older != null && question.replacement == Replacement.Import) {
            Content(
                title = when (question.kept) {
                    Kept.NowInsteadOfOlder -> R.string.import_older_deleted
                    else -> R.string.import_older_stays
                },
                content = older.content,
                time = older.time
            )
        }
    }
}

@Composable
private fun Content(@StringRes title: Int, content: BackupSummary, time: OffsetDateTime? = null) {
    Column {
        Text(
            text = stringResource(title),
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            stringResource(
                R.string.import_content,
                count(R.plurals.import_exercises, content.exercises),
                count(R.plurals.import_routines, content.routines),
                count(R.plurals.import_workouts, content.workouts)
            )
        )
        content.dates?.let { dates ->
            val first = timeText(dates.start, R.string.import_date_pattern)
            val last = timeText(dates.endInclusive, R.string.import_date_pattern)
            Text(if (first == last) first else stringResource(R.string.import_dates, first, last))
        }
        time?.let {
            Text(stringResource(R.string.import_as_of, timeText(it, R.string.import_time_pattern)))
        }
    }
}

@Composable
private fun count(@PluralsRes text: Int, number: Int) = pluralStringResource(text, number, number)
