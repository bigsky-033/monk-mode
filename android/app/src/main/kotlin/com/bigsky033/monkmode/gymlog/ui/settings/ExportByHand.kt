package com.bigsky033.monkmode.gymlog.ui.settings

import android.net.Uri
import com.bigsky033.monkmode.gymlog.data.BackupImports
import com.bigsky033.monkmode.gymlog.data.ExportFailure
import com.bigsky033.monkmode.gymlog.data.ExportFiles
import com.bigsky033.monkmode.gymlog.data.ExportKind
import com.bigsky033.monkmode.gymlog.data.FileContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The [name] of a new file, and what to write into it. That is only made when it is known where the file goes. */
class FileToExport(val name: String, val makeContent: suspend () -> FileContent)

/**
 * The steps of an export that the user starts, through Android's file dialog or its share menu. [makeFile] says what the
 * file is at that moment. When the export fails, [ExportFiles] tells the user.
 */
class ExportByHand(
    val kind: ExportKind,
    private val scope: CoroutineScope,
    private val files: ExportFiles,
    private val imports: BackupImports,
    private val makeFile: () -> FileToExport
) {
    private val mutableToShare = MutableStateFlow<Uri?>(null)

    /** The file to open the share menu with. */
    val toShare: StateFlow<Uri?> = mutableToShare.asStateFlow()

    /**
     * From a tap until the file dialog or the share menu is closed. Their answer may never come, for example when Android
     * ends the app. So this is only here, and goes away with the screen. What runs without them is in [ExportFiles].
     */
    private var isAsking = false

    /** So that a second tap starts no second export or import, and they never run at the same time. */
    val isBusy get() = isAsking || files.isRunning || imports.step.value != null

    /** Before a dialog of Android opens, also one for an import. Returns whether it may. */
    fun startAsking(): Boolean {
        if (isBusy) return false
        isAsking = true
        clearMessages()
        return true
    }

    /** The dialog is closed, or did not open. */
    fun stopAsking() {
        isAsking = false
    }

    /** Returns the name to open the file dialog with. Null when an export is going on. */
    fun startSaving(): String? = if (startAsking()) makeFile().name else null

    /**
     * The answer of the file dialog. Null when the user has left it without a choice. After Android has ended the app
     * meanwhile, this is all that a new screen gets.
     */
    fun save(place: Uri?) {
        if (place != null) {
            val makeContent = makeFile().makeContent
            start { files.save(place, kind, makeContent) }
        }
        stopAsking()
    }

    /** The phone has no file dialog. */
    fun cannotChoosePlace() {
        stopAsking()
        files.report(ExportFailure.NoFileDialog)
    }

    fun share() {
        if (isBusy) return
        isAsking = true
        val file = makeFile()
        start {
            val address = files.share(file.name, file.makeContent)
            isAsking = address != null
            mutableToShare.value = address
        }
    }

    /** It must not open again when Android creates the screen again. */
    fun shareMenuOpened() {
        mutableToShare.value = null
    }

    fun shareMenuClosed() = stopAsking()

    /** An older one must not hide the next one. */
    fun clearMessages() {
        files.clearSaved()
        imports.clearDone()
    }

    /** Undispatched, so that [ExportFiles] knows of it before the next tap. */
    private fun start(export: suspend () -> Unit) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { export() }
    }
}
