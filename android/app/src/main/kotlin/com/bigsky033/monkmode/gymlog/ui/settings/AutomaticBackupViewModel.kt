package com.bigsky033.monkmode.gymlog.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.AutomaticBackups
import com.bigsky033.monkmode.gymlog.data.BackupStatus
import com.bigsky033.monkmode.gymlog.data.BackupTrouble
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** For the question that covers every screen, and for Settings. Everything itself is in [AutomaticBackups]. */
@HiltViewModel
class AutomaticBackupViewModel @Inject constructor(private val backups: AutomaticBackups) :
    ViewModel() {
    val isOffering: StateFlow<Boolean> = backups.isOffering
    val failure: StateFlow<BackupTrouble?> = backups.failure

    /** Null until the settings are read. */
    val status: StateFlow<BackupStatus?> =
        backups.status.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    /** From a tap until the folder picker is closed. When Android ends the app meanwhile, it goes away with the screen. */
    private var isChoosing = false

    /** Each time the user comes to the app. */
    fun comeToFront() {
        backups.tryAgain()
    }

    /** Returns whether to open the folder picker. It must not open twice. */
    fun startChoosing(): Boolean {
        if (isChoosing) return false
        isChoosing = true
        close()
        return true
    }

    /**
     * The answer of the folder picker. Null when the user has left it without a choice. After Android has ended the app
     * meanwhile, this is all that a new screen gets.
     */
    fun choose(folder: Uri?) {
        isChoosing = false
        if (folder != null) backups.choose(folder)
    }

    /** Without a question before, because no file goes away, and the folder is easy to choose again. */
    fun turnOff() {
        backups.turnOff()
    }

    fun cannotChoose() = backups.report(BackupTrouble.NoFolderPicker).also { isChoosing = false }

    /** The user has read the question or the message. */
    fun close() {
        backups.closeOffer()
        backups.clearFailure()
    }
}
