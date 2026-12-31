package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDateTime

/**
 * The name for the file of an Automatic Backup from this [time], such as `gym-log-auto-20300514-193200.json`. When it is
 * one of the [taken] ones, the next second that is free counts. Folders differ in whether capitals matter, so here they
 * do not.
 */
fun automaticBackupName(time: LocalDateTime, taken: Collection<String>): String =
    generateSequence(time) { it.plusSeconds(1) }
        .map { "gym-log-auto-${FileTime.format(it)}.json" }
        .first { name -> taken.none { it.equals(name, ignoreCase = true) } }
