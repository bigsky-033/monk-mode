package com.bigsky033.monkmode.gymlog.data

import android.net.Uri
import androidx.core.net.toUri
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.DecodedBackup
import com.bigsky033.monkmode.gymlog.domain.asInFile
import com.bigsky033.monkmode.gymlog.domain.automaticBackupName
import com.bigsky033.monkmode.gymlog.domain.decodeBackup
import com.bigsky033.monkmode.gymlog.domain.encodeBackup
import com.bigsky033.monkmode.gymlog.domain.isAutomaticBackup
import com.bigsky033.monkmode.gymlog.domain.outdatedBackups
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** The app does not get to the folder of the user. */
class FolderLostException(cause: Throwable) : Exception(cause)

/** Saves one Automatic Backup. [AutomaticBackups] decides when. */
class BackupSaver @Inject constructor(
    private val data: GymLogData,
    private val settings: SettingsStore,
    private val clock: Clock
) {
    /**
     * Saves the gym log as a new file in the [folder], and reads it back. Returns until when everything is in there, or
     * null when the gym log is empty, because then there is nothing to save.
     *
     * When it throws, or somebody cancels it, there is no new file, unless the app behind the folder refuses to delete it.
     * All others are as before.
     */
    suspend fun saveTo(folder: BackupFolder): Instant? {
        val names = runCatching {
            check(folder.hasAccess) { "The access is gone" }
            folder.content().map { it.name }
        }.getOrElse { throw FolderLostException(it) }
        // This waits for every change that the user has made before. So none of them is newer than the time.
        if (data.isEmpty()) return null
        val time = clock.instant().atZone(clock.zone)
        val log = data.readAll()
        val file = folder.create(automaticBackupName(time.toLocalDateTime(), names))
        remember(folder) {
            it.copy(files = it.files + "$file", unfinished = it.unfinished + "$file")
        }
        try {
            folder.write(file) { encodeBackup(log, time.toOffsetDateTime(), it) }
            check(folder.has(file, log)) { "The file has something else" }
            // Nobody waits for it any more, and the gym log can be another one by now
            currentCoroutineContext().ensureActive()
        } catch (failure: Throwable) {
            withContext(NonCancellable) {
                if (runCatching { folder.delete(file) }.getOrDefault(false)) {
                    remember(folder) { it.without(listOf("$file")) }
                }
            }
            throw failure
        }
        // Also when the phone had no space to store its address before
        remember(folder) {
            it.copy(files = it.files - "$file" + "$file", unfinished = it.unfinished - "$file")
        }
        return time.toInstant()
    }

    /**
     * Deletes the oldest Automatic Backups, and what is left of one that was interrupted. Only for the time right after a
     * new one has worked. What cannot be deleted now has another chance after the next one.
     */
    suspend fun deleteOlder(folder: BackupFolder) {
        val status = settings.backup.first()
        val new = status.files.lastOrNull() ?: return
        // Never all with such a name: Backups of another phone can be there, too, or from before a new installation
        val listed = folder.content()
            .filter { it.isFile && isAutomaticBackup(it.name) }
            .map { "${it.address}" }
        val files = status.files.filter { it in listed || it == new }
        val unknown = files.filter { it in status.unfinished }
            .associateWith { folder.hasComplete(it) }
        val complete = files.filter { it !in unknown || unknown[it] == true }
        val broken = files.filter { unknown[it] == false }
        // The app behind the folder can have given the new one another name. Then nobody could ever delete it, and only the
        // old ones would become fewer.
        val unwanted = if (new in listed) broken + outdatedBackups(complete) else emptyList()
        val deleted = unwanted.filter {
            currentCoroutineContext().ensureActive()
            runCatching { folder.delete(it.toUri()) }.getOrDefault(false)
        }
        remember(folder) {
            it.copy(unfinished = it.unfinished - complete.toSet())
                .without(status.files - files.toSet() + deleted)
        }
    }

    /** Null when it cannot be read right now. */
    private fun BackupFolder.hasComplete(file: String): Boolean? =
        runCatching { decodeBackup { read(file.toUri()) } is DecodedBackup.Complete }.getOrNull()

    /** Not when the user has chosen another folder meanwhile, or none. */
    private suspend fun remember(folder: BackupFolder, change: (BackupStatus) -> BackupStatus) =
        withContext(NonCancellable) {
            settings.changeBackup { if (it.isAbout(folder)) change(it) else it }
        }

    private fun BackupStatus.isAbout(folder: BackupFolder) =
        this.folder?.address == "${folder.address}"

    private fun BackupStatus.without(files: Collection<String>) =
        copy(files = this.files - files.toSet(), unfinished = unfinished - files.toSet())

    private fun BackupFolder.has(file: Uri, log: Backup): Boolean {
        val copy = decodeBackup { read(file) } as? DecodedBackup.Complete
        return copy?.backup?.asInFile() == log.asInFile()
    }
}
