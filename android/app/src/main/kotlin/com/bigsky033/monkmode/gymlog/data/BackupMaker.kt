package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.backupFileName
import com.bigsky033.monkmode.gymlog.domain.encodeBackup
import java.time.Clock
import java.time.LocalDateTime
import java.time.OffsetDateTime
import javax.inject.Inject

/**
 * The one place that makes the file of a Backup. It does not matter where the file goes. There is none for only some dates,
 * because an import replaces the whole gym log. A Table Export can have only some.
 */
class BackupMaker @Inject constructor(private val data: GymLogData, private val clock: Clock) {
    fun fileName(): String = backupFileName(LocalDateTime.now(clock))

    /** What is in the gym log now. */
    suspend fun content(): FileContent {
        val log = data.readAll()
        val time = OffsetDateTime.now(clock)
        return FileContent { encodeBackup(log, time, it) }
    }
}
