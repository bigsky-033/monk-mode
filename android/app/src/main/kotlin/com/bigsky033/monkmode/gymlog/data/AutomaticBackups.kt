package com.bigsky033.monkmode.gymlog.data

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/**
 * Saves a Backup after each Finish, in the folder that the user has chosen. No screen waits for it, and nothing that goes
 * wrong here reaches the Workout.
 */
@Singleton
class AutomaticBackups @Inject constructor(
    @ApplicationContext private val context: Context,
    private val saver: BackupSaver,
    private val data: GymLogData,
    private val settings: SettingsStore,
    private val imports: BackupImports,
    finished: FinishedWorkouts
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** One Backup after the other. */
    private val turn = Mutex()

    /** So that the app keeps the access to the folder that it knows, and to no other. */
    private val choice = Mutex()

    /** How long one may take, and then deleting the older ones. A very large gym log needs some seconds. */
    internal var limit = 2.minutes

    /** How the last one went, when the phone could not even store that, such as without free space. */
    private val unstored = MutableStateFlow<BackupStatus?>(null)

    val status: Flow<BackupStatus> = combine(settings.backup, unstored) { stored, unstored ->
        unstored?.takeIf { it.folder == stored.folder } ?: stored
    }

    private val mutableFailure = MutableStateFlow<BackupTrouble?>(null)

    /** Why the last one has failed, until the user knows of it. The app shows it, whichever screen is open. */
    val failure: StateFlow<BackupTrouble?> = mutableFailure.asStateFlow()

    private val mutableIsOffering = MutableStateFlow(false)

    /**
     * Whether to ask the user for a folder. It happens once, after the first time that they press Finish without one. Not
     * after a Forgotten Workout, because the question would cover the Undo for it.
     */
    val isOffering: StateFlow<Boolean> = mutableIsOffering.asStateFlow()

    init {
        scope.launch {
            // What is finished during a Backup leads to only one more, because this skips all numbers but the last
            finished.count.collect { if (it > 0) safely { save(isQuiet = false) } }
        }
        scope.launch { finished.countByUser.collect { if (it > 0) safely { offer() } } }
    }

    private suspend fun offer() {
        if (settings.offerBackupFolder()) mutableIsOffering.value = true
    }

    /** The user has answered, whatever the answer is. */
    fun closeOffer() {
        mutableIsOffering.value = false
    }

    /** The user has chosen the folder with this [address]. A first Backup shows at once whether it works. */
    fun choose(address: Uri): Job = scope.launch { safely { chooseNow(address) } }

    private suspend fun chooseNow(address: Uri) {
        val folder = open("$address")
        val before = choice.withLock {
            val status = settings.findBackup()
            val before = status?.folder?.address
            val hadAccess = folder.hasAccess
            // On a new phone or after a new installation, Android brings back the settings, but not the access. The Backups
            // from before can be all that the user has. So they must stay, and this is stored before there is access. They
            // also stay when nobody knows whose they are.
            val isFromBefore = status == null || (before == "$address" && !hadAccess)
            if (isFromBefore) settings.forgetBackupFiles().onFailure { return }
            runCatching { folder.keepAccess() }
                .onFailure { return report(BackupTrouble.FolderLost) }
            val name = runCatching { inTime { folder.name() } }.getOrDefault("")
            settings.saveBackupFolder(ChosenFolder("$address", name)).onFailure {
                if (!hadAccess) folder.giveAccessBack()
                return
            }
            before
        }
        if (before != null) giveAccessBack(before)
        save(isQuiet = false)
    }

    /** The user wants no more of them. What is in the folder stays there. */
    fun turnOff(): Job = scope.launch { safely { turnOffNow() } }

    private suspend fun turnOffNow() {
        val before = choice.withLock {
            settings.backup.first().folder.also {
                settings.forgetBackupFolder().onFailure { return }
            }
        }
        clearFailure()
        if (before != null) giveAccessBack(before.address)
    }

    /** Only after a running Backup, which still needs it, and not when the user has chosen the same folder again. */
    private suspend fun giveAccessBack(address: String) = turn.withLock {
        choice.withLock {
            val isChosen = settings.backup.first().folder?.address == address
            if (!isChosen) runCatching { open(address).giveAccessBack() }
        }
    }

    /**
     * The app was opened. If the last Backup did not work, or if the app was ended before it was done, this makes up for it.
     * On a new phone, the first time finds out that the folder is not there. The user only sees it in Settings.
     */
    fun tryAgain(): Job = scope.launch {
        safely { turn.withLock { if (isMissing()) saveNow(isQuiet = true) } }
    }

    private suspend fun isMissing(): Boolean {
        val status = status.first()
        val folder = status.folder ?: return false
        return status.trouble != null || !open(folder.address).hasAccess ||
            data.isAnyFinishedSince(status.lastSaved ?: Instant.EPOCH)
    }

    private fun open(address: String) = BackupFolder(context.contentResolver, address.toUri())

    private suspend fun save(isQuiet: Boolean) = turn.withLock { saveNow(isQuiet) }

    private suspend fun saveNow(isQuiet: Boolean) {
        val status = settings.findBackup()
        // The user can count on a Backup, and nobody knows where it has to go
        if (status == null && !isQuiet) report(BackupTrouble.NotSaved)
        val folder = status?.folder ?: return
        if (saveTo(folder, isQuiet) == null) return
        // It has a time of its own, and the user does not hear of it. The Backup is there, and the next one makes up for it.
        runCatching { inTime { saver.deleteOlder(open(folder.address)) } }
            .onFailure { Log.w("MonkMode", "Older Automatic Backups are still there", it) }
    }

    /** Returns null when there is no new one. */
    private suspend fun saveTo(folder: ChosenFolder, isQuiet: Boolean): Instant? {
        val result = runCatching {
            imports.withoutImport { inTime { saver.saveTo(open(folder.address)) } }
        }
        val trouble = result.exceptionOrNull()?.let {
            Log.w("MonkMode", "No Automatic Backup", it)
            if (it is FolderLostException) BackupTrouble.FolderLost else BackupTrouble.NotSaved
        }
        val change = { status: BackupStatus ->
            // The user can have chosen another one meanwhile
            if (status.folder != folder) {
                status
            } else {
                status.copy(lastSaved = result.getOrNull() ?: status.lastSaved, trouble = trouble)
            }
        }
        val isStored = settings.changeBackup(change).isSuccess
        val now = settings.backup.first()
        unstored.value = if (isStored) null else change(now)
        val isNews = trouble == null || !isQuiet
        if (isNews && now.folder == folder) mutableFailure.value = trouble
        return result.getOrNull()
    }

    /** Nobody can end a call to an app that does not answer. But nobody has to wait for it either. */
    private suspend fun <T> inTime(work: suspend () -> T): T {
        val running = scope.async { work() }
        try {
            return withTimeout(limit) { running.await() }
        } finally {
            running.cancel()
        }
    }

    /** Whatever happens, the app goes on, and so does this with the next Workout. */
    private suspend fun safely(work: suspend () -> Unit) {
        runCatching { work() }.onFailure { Log.w("MonkMode", "No Automatic Backup", it) }
    }

    /** The user must hear of it. */
    fun report(trouble: BackupTrouble) {
        mutableFailure.value = trouble
    }

    /** The user knows of [failure]. */
    fun clearFailure() {
        mutableFailure.value = null
    }
}
