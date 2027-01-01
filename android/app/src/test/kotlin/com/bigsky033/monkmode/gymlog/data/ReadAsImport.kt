package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.DecodedBackup
import com.bigsky033.monkmode.gymlog.domain.decodeBackup
import kotlin.test.fail

/** What an import would read from a Backup that is made now. Fails when it would refuse that file. */
suspend fun GymLogData.readAsImport(): Backup {
    val file = textOf(BackupMaker(this, TestClock()).content()).encodeToByteArray()
    return when (val decoded = decodeBackup { file.inputStream() }) {
        is DecodedBackup.Complete -> decoded.backup
        is DecodedBackup.Refused -> fail("The import refuses it: ${decoded.problem}")
    }
}
