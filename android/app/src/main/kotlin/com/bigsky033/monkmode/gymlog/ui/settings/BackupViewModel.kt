package com.bigsky033.monkmode.gymlog.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.BackupMaker
import com.bigsky033.monkmode.gymlog.data.ExportFailure
import com.bigsky033.monkmode.gymlog.data.ExportFiles
import com.bigsky033.monkmode.gymlog.ui.Message
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BackupState(
    /** The file to open the share menu with. */
    val toShare: Uri? = null,
    val message: Message? = null
)

/** Exports a Backup. When that fails, [ExportFiles] tells the user. */
@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backups: BackupMaker,
    private val files: ExportFiles
) : ViewModel() {
    private val mutableState = MutableStateFlow(BackupState())
    val state: StateFlow<BackupState> = mutableState.asStateFlow()

    /**
     * From a tap until the file dialog or the share menu is closed. Their answer may never come, for example when Android
     * ends the app. So this is only here, and goes away with the screen. What runs without them is in [ExportFiles].
     */
    private var isAsking = false

    /** So that a second tap starts no second export. */
    private val isBusy get() = isAsking || files.isRunning

    init {
        viewModelScope.launch {
            // It can also be from an earlier visit. This screen can be gone in a moment, so it only takes a look here.
            files.isSaved.collect { isSaved ->
                val message = if (isSaved) Message(R.string.backup_saved) else null
                mutableState.update { it.copy(message = message) }
            }
        }
    }

    /** Returns the name to open the file dialog with. Null when an export is going on. */
    fun startSaving(): String? {
        if (isBusy) return null
        isAsking = true
        return backups.fileName()
    }

    /**
     * The answer of the file dialog. Null when the user has left it without a choice. After Android has ended the app
     * meanwhile, this is all that a new screen gets.
     */
    fun save(place: Uri?) {
        if (place != null) start { files.save(place, backups::text) }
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

    /** The user has had enough time to read the [message]. */
    fun closeMessage(message: Message) {
        if (state.value.message == message) files.clearSaved()
    }

    /** Undispatched, so that [ExportFiles] knows of it before the next tap. */
    private fun start(export: suspend () -> Unit) {
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) { export() }
    }
}
