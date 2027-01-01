package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.encodeBackup
import java.io.ByteArrayOutputStream
import java.time.OffsetDateTime

/** The whole text that the app writes into the file. */
fun encodeBackup(backup: Backup, exportedAt: OffsetDateTime): String =
    textOf { encodeBackup(backup, exportedAt, it) }

/** Everything that [content] writes. */
fun textOf(content: FileContent): String =
    ByteArrayOutputStream().also(content::writeTo).toByteArray().decodeToString()
