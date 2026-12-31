package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.SavedWorkout
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.encodeBackup
import com.bigsky033.monkmode.gymlog.domain.finishForgotten
import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.time.OffsetDateTime
import java.time.ZoneOffset
import kotlinx.serialization.Serializable

/**
 * What an import has brought. It is not a copy, but enough to tell whether the user has changed something since then.
 *
 * What the app does by itself is no change by the user: it finishes a Forgotten Workout, or deletes it, on any day after
 * the import. The user may take that back. So a Workout in progress can be one of two things, and still be the same.
 */
@Serializable
internal data class ImportedData(
    /** Stands for everything that is not [inProgress]. */
    private val finished: String,
    /** By date, what stands for the Workout as it was in the file, and as the app would finish it. */
    private val inProgress: Map<String, List<String>>
) {
    constructor(backup: Backup) : this(
        finished = backup.only { it.finished }.fingerprint(),
        inProgress = backup.workouts.map { it.workout }.filter { !it.finished }.associate {
            "${it.date}" to listOf(fingerprint(it), fingerprint(it.finishForgotten()))
        }
    )

    /** Whether the user has changed nothing until [now]. */
    fun isSameAs(now: Backup): Boolean {
        val workouts = now.workouts.associate { "${it.workout.date}" to it.workout }
        return finished == now.only { "${it.date}" !in inProgress }.fingerprint() &&
            inProgress.all { (date, same) -> fingerprint(workouts[date]) in same }
    }
}

/** With everything else that it has. */
private fun Backup.only(filter: (Workout) -> Boolean) =
    copy(workouts = workouts.filter { filter(it.workout) })

private fun fingerprint(workout: Workout?): String {
    val saved = workout?.let { SavedWorkout(it, NoTime.toInstant()) }
    return Backup(emptyList(), emptyList(), listOfNotNull(saved)).fingerprint()
}

/** The same for the same content, whenever it was changed. */
private fun Backup.fingerprint(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val nowhere = object : OutputStream() {
        override fun write(byte: Int) = Unit
    }
    val timeless = copy(workouts = workouts.map { it.copy(changedAt = NoTime.toInstant()) })
    encodeBackup(timeless.inOrder(), NoTime, DigestOutputStream(nowhere, digest))
    return digest.digest().joinToString("") { "%02x".format(it) }
}

private val NoTime = OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC)
