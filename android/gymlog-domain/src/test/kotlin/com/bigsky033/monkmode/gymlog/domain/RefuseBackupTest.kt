package com.bigsky033.monkmode.gymlog.domain

import kotlin.test.Test
import kotlin.test.assertEquals

/** Each test changes the stored file a little. */
class RefuseBackupTest {
    @Test
    fun `an empty file`() {
        assertRefused(BackupProblem.Empty, "")
        assertRefused(BackupProblem.Empty, " \n")
    }

    @Test
    fun `a file that is no Backup`() {
        assertRefused(BackupProblem.NotABackup, "Back squat 62.5 x 4")
        assertRefused(BackupProblem.NotABackup, "[]")
        assertRefused(BackupProblem.NotABackup, "{}")
        assertRefused(BackupProblem.NotABackup, "{\"mood\": \"good\"}")
        assertRefused(BackupProblem.NotABackup, "\u0000".repeat(5_000))
        assertRefused(BackupProblem.NotABackup, "[".repeat(1_000_000))
        assertRefused(BackupProblem.NotABackup, "\"" + "a".repeat(1_000_000))
        assertRefused(BackupProblem.NotABackup, "monk-mode/gym-log" to "monk-mode/reading-log")
        val picture = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertRefused(BackupProblem.NotABackup, picture)
    }

    @Test
    fun `a file from a newer version of the app`() {
        assertRefused(BackupProblem.NewerVersion, "\"version\": 1" to "\"version\": 2")
        // Whatever that version looks like
        assertRefused(
            BackupProblem.NewerVersion,
            "{\"format\": \"monk-mode/gym-log\", \"exercises\": {}, \"version\": 3}"
        )
    }

    /** They belong to version 1, but this app does not have them yet. */
    @Test
    fun `a file with Routines and Targets`() {
        val routine = "{\"id\": \"r\", \"name\": \"Bench day\", \"entries\": []}"
        assertRefused(BackupProblem.NewerVersion, "\"routines\": []" to "\"routines\": [$routine]")
        val entry = "\"exerciseId\": \"ex-5\""
        listOf("\"routineId\": \"r\"", "\"targetSets\": 3").forEach {
            assertRefused(BackupProblem.NewerVersion, entry to "$entry, $it")
        }
        listOf("targetReps", "routineNote").forEach {
            val empty = "$entry[^}]*?\"$it\": \"".toRegex()
            assertRefused(BackupProblem.NewerVersion, sample.replaceOnce(empty, "$010–12"))
        }
    }

    @Test
    fun `a file that was cut off, wherever that was`() {
        val bytes = sample.encodeToByteArray()
        val enoughToKnow = sample.indexOf("gym-log") + "gym-log".length
        (enoughToKnow until bytes.size).forEach {
            assertRefused(BackupProblem.Damaged, bytes.copyOf(it))
        }
        (1 until enoughToKnow).forEach {
            assertRefused(BackupProblem.NotABackup, bytes.copyOf(it))
        }
    }

    @Test
    fun `a damaged file`() {
        assertRefused(BackupProblem.Damaged, "$sample}")
        assertRefused(BackupProblem.Damaged, "\"version\": 1" to "\"version\": 0")
        assertRefused(BackupProblem.Damaged, "\"version\": 1," to "")
        assertRefused(BackupProblem.Damaged, "\"version\": 1" to "\"version\": \"one\"")
        assertRefused(BackupProblem.Damaged, "\"routines\": []," to "")
        // A mark that is missing could have been true
        assertRefused(BackupProblem.Damaged, "\"performed\": false," to "")
        assertRefused(BackupProblem.Damaged, "\"reps\": 25" to "\"reps\": 25.5")
        assertRefused(BackupProblem.Damaged, "\"reps\": 25" to "\"reps\": 99999999999")
    }

    /** Such as when another app has saved it for another language. */
    @Test
    fun `a file whose letters are damaged`() {
        assertRefused(BackupProblem.Damaged, sample.toByteArray(charset("EUC-KR")))
        assertRefused(BackupProblem.NotABackup, sample.toByteArray(Charsets.UTF_16))
    }

    private fun assertRefused(problem: BackupProblem, change: Pair<Any, String>) {
        val (old, new) = change
        val text = when (old) {
            is Regex -> sample.replaceOnce(old, new)
            else -> sample.replaceOnce("$old", new)
        }
        assertRefused(problem, text)
    }

    private fun assertRefused(problem: BackupProblem, text: String) =
        assertRefused(problem, text.toByteArray())

    private fun assertRefused(problem: BackupProblem, file: ByteArray) =
        assertEquals(DecodedBackup.Refused(problem), decodeBackup { file.inputStream() })
}
