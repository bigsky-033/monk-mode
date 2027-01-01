package com.bigsky033.monkmode.gymlog.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.BackupImports
import com.bigsky033.monkmode.gymlog.data.BackupMaker
import com.bigsky033.monkmode.gymlog.data.ExportFailure
import com.bigsky033.monkmode.gymlog.data.ExportFiles
import com.bigsky033.monkmode.gymlog.data.ExportKind
import com.bigsky033.monkmode.gymlog.data.ImportProblem
import com.bigsky033.monkmode.gymlog.data.PreviousData
import com.bigsky033.monkmode.gymlog.data.Replacement
import com.bigsky033.monkmode.gymlog.ui.Message
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BackupState(
    /** The file to open the share menu with. */
    val toShare: Uri? = null,
    /** What was there before the last import. */
    val previousData: PreviousData? = null,
    val message: Message? = null
)

/** Exports and imports a Backup. When that fails, [ExportFiles] or [BackupImports] tells the user. */
@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backups: BackupMaker,
    private val files: ExportFiles,
    private val imports: BackupImports
) : ViewModel() {
    private val mutableState = MutableStateFlow(BackupState())
    val state: StateFlow<BackupState> = mutableState.asStateFlow()

    /**
     * From a tap until the file dialog or the share menu is closed. Their answer may never come, for example when Android
     * ends the app. So this is only here, and goes away with the screen. What runs without them is in [ExportFiles].
     */
    private var isAsking = false

    /** So that a second tap starts no second export or import, and they never run at the same time. */
    private val isBusy get() = isAsking || files.isRunning || imports.step.value != null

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

    /** Returns the name to open the file dialog with. Null when an export is going on. */
    fun startSaving(): String? {
        if (isBusy) return null
        isAsking = true
        clearMessages()
        return backups.fileName()
    }

    /**
     * The answer of the file dialog. Null when the user has left it without a choice. After Android has ended the app
     * meanwhile, this is all that a new screen gets.
     */
    fun save(place: Uri?) {
        if (place != null) start { files.save(place, ExportKind.Backup, backups::text) }
        isAsking = false
    }

    /** The phone has no file dialog. */
    fun cannotChoosePlace() {
        isAsking = false
        files.report(ExportFailure.NoFileDialog)
    }

    fun share() {
        if (isBusy) return
        isAsking = true
        start {
            val file = files.share(backups.fileName(), backups::text)
            isAsking = file != null
            mutableState.update { it.copy(toShare = file) }
        }
    }

    /** It must not open again when Android creates the screen again. */
    fun shareMenuOpened() = mutableState.update { it.copy(toShare = null) }

    fun shareMenuClosed() {
        isAsking = false
    }

    /** Returns whether to open the file dialog. */
    fun startImport(): Boolean {
        if (isBusy) return false
        isAsking = true
        clearMessages()
        return true
    }

    /** The answer of the file dialog, as in [save]. From here on, [BackupImports] asks and tells the user. */
    fun import(file: Uri?) {
        isAsking = false
        if (file != null) imports.read(file)
    }

    /** The phone has no file dialog. */
    fun cannotChooseFile() {
        isAsking = false
        imports.report(Replacement.Import, ImportProblem.NoFileDialog)
    }

    /** Brings the Previous Data back, after a question. */
    fun restore() {
        if (isBusy) return
        clearMessages()
        imports.readPreviousData()
    }

    /** The user has had enough time to read the [message]. */
    fun closeMessage(message: Message) {
        if (state.value.message == message) clearMessages()
    }

    /** An older one must not hide the next one. */
    private fun clearMessages() {
        files.clearSaved()
        imports.clearDone()
    }

    /** Undispatched, so that [ExportFiles] knows of it before the next tap. */
    private fun start(export: suspend () -> Unit) {
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) { export() }
    }
}

private val ExportKind.savedText
    get() = when (this) {
        ExportKind.Backup -> R.string.backup_saved
    }
