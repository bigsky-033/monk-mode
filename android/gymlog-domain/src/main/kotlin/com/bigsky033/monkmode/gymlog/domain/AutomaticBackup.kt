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

/** The new one included. */
private const val KEPT_BACKUPS = 10

/** Without `\d`, because on Android that also stands for the digits of other scripts. */
private val AutomaticName = Regex("gym-log-auto-[0-9]{8}-[0-9]{6}\\.json")

/** Whether an Automatic Backup can have this [name]. No file with another one is ever touched. */
fun isAutomaticBackup(name: String): Boolean = AutomaticName.matches(name)

/**
 * Which of the [saved] ones are too old. They are in the order in which the app has saved them, and the new one is the
 * last. The time in a name does not say that, because the clock can have been wrong.
 */
fun <T> outdatedBackups(saved: List<T>): List<T> = saved.dropLast(KEPT_BACKUPS)
