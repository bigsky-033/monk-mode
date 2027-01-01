package com.bigsky033.monkmode.gymlog.domain

import java.io.ByteArrayOutputStream
import java.time.OffsetDateTime

/** The whole text that the app writes into the file. */
internal fun encodeBackup(backup: Backup, exportedAt: OffsetDateTime): String =
    ByteArrayOutputStream().also { encodeBackup(backup, exportedAt, it) }
        .toByteArray().decodeToString()
