package com.bigsky033.monkmode.gymlog.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.BackupImports
import com.bigsky033.monkmode.gymlog.data.BackupMaker
import com.bigsky033.monkmode.gymlog.data.ExportFiles
import com.bigsky033.monkmode.gymlog.data.ExportKind
import com.bigsky033.monkmode.gymlog.data.ImportProblem
import com.bigsky033.monkmode.gymlog.data.PreviousData
import com.bigsky033.monkmode.gymlog.data.Replacement
import com.bigsky033.monkmode.gymlog.data.contentOf
import com.bigsky033.monkmode.gymlog.ui.Message
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BackupState(
    /** What was there before the last import. */
    val previousData: PreviousData? = null,
    val message: Message? = null
)

/** Exports and imports a Backup. When that fails, [ExportFiles] or [BackupImports] tells the user. */
@HiltViewModel
class BackupViewModel @Inject constructor(
    backups: BackupMaker,
    files: ExportFiles,
    private val imports: BackupImports
) : ViewModel() {
    private val mutableState = MutableStateFlow(BackupState())
    val state: StateFlow<BackupState> = mutableState.asStateFlow()

    val export = ExportByHand(ExportKind.Backup, viewModelScope, files, imports) {
        FileToExport(backups.fileName()) { contentOf(backups.text()) }
    }

    init {
        viewModelScope.launch {
            // It can also be from an earlier visit. This screen can be gone in a moment, so it only takes a look here.
            combine(files.saved, imports.done) { saved, done ->
                when (done) {
                    Replacement.Import -> Message(R.string.import_done)
                    Replacement.Restore -> Message(R.string.import_restored)
                    null -> saved?.let { Message(it.savedText) }
                }
            }.collect { message -> mutableState.update { it.copy(message = message) } }
        }
        viewModelScope.launch {
            imports.previousData.collect { data ->
                mutableState.update { it.copy(previousData = data) }
            }
        }
    }

    /** Returns whether to open the file dialog. */
    fun startImport(): Boolean = export.startAsking()

    /** The answer of the file dialog, as in [ExportByHand.save]. From here on, [BackupImports] asks and tells the user. */
    fun import(file: Uri?) {
        export.stopAsking()
        if (file != null) imports.read(file)
    }

    /** The phone has no file dialog. */
    fun cannotChooseFile() {
        export.stopAsking()
        imports.report(Replacement.Import, ImportProblem.NoFileDialog)
    }

    /** Brings the Previous Data back, after a question. */
    fun restore() {
        if (export.isBusy) return
        export.clearMessages()
        imports.readPreviousData()
    }

    /** The user has had enough time to read the [message]. */
    fun closeMessage(message: Message) {
        if (state.value.message == message) export.clearMessages()
    }
}

private val ExportKind.savedText
    get() = when (this) {
        ExportKind.Backup -> R.string.backup_saved
        ExportKind.Table -> R.string.table_saved
    }
