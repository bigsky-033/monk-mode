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

    @Test
    fun `an Exercise that cannot be right`() {
        assertRefused(BackupProblem.Damaged, "\"id\": \"ex-6\"" to "\"id\": \"ex-5\"")
        assertRefused(BackupProblem.Damaged, "\"바벨\"," to "\"하체\",")
        // Without a unit, and with one that it cannot have
        assertRefused(BackupProblem.Damaged, ",\n *\"defaultUnit\": \"lb\"".toRegex() to "")
        assertRefused(BackupProblem.Damaged, "\"cardio\"" to "\"cardio\", \"defaultUnit\": \"kg\"")
        val parts = "(\"parts\": )\\[[^]]*\"cardio\"[^]]*]".toRegex()
        assertRefused(BackupProblem.Damaged, parts to "$1[]")
        // An only Part has nothing to share its weight with
        val weight = "(하체\"\n *],\n *\"parts\": [^]]*],\n *\"sharedWeight\": )false".toRegex()
        assertRefused(BackupProblem.Damaged, weight to "$1true")
    }

    @Test
    fun `a Workout that cannot be right`() {
        // Only what was done is in a finished Workout
        assertRefused(BackupProblem.Damaged, "\"finished\": false" to "\"finished\": true")
        // An entry has at least one Set
        val sets = "(\"exerciseId\": \"ex-3\"[^\\[]*\"sets\": )[^\\]]*][^\\]]*]".toRegex()
        assertRefused(BackupProblem.Damaged, sets to "$1[]")
    }

    @Test
    fun `an unknown Exercise Type or unit`() {
        assertRefused(BackupProblem.UnknownType, "\"cardio\"" to "\"swimming\"")
        assertRefused(
            BackupProblem.UnknownType,
            "\"defaultUnit\": \"lb\"" to "\"defaultUnit\": \"st\""
        )
        assertRefused(BackupProblem.UnknownType, "\"unit\": \"lb\"" to "\"unit\": \"st\"")
    }

    @Test
    fun `a Workout with an Exercise that is missing`() {
        val entry = "\"exerciseId\": \"ex-5\""
        assertRefused(BackupProblem.MissingExercise, entry to "\"exerciseId\": \"ex-8\"")
    }

    /** The same rule as in the catalog. */
    @Test
    fun `two Exercises with the same name`() {
        assertRefused(BackupProblem.DuplicateName, "\"에어 스쿼트\"" to "\"일립티컬\"")
        // With an Alias, written in another way
        assertRefused(BackupProblem.DuplicateName, "\"에어 스쿼트\"" to "\"ＢＡＣＫsquat\"")
        assertRefused(BackupProblem.DuplicateName, "\"back squat\"" to "\"백스쿼트\"")
        // Two Parts
        assertRefused(BackupProblem.DuplicateName, "\"해머\"" to "\"프리처\"")
    }

    @Test
    fun `something without a name`() {
        listOf("\"일립티컬\"", "\"back squat\"", "\"하체\"", "\"해머\"").forEach {
            assertRefused(BackupProblem.MissingName, it to "\"\"")
            assertRefused(BackupProblem.MissingName, it to "\" \\n\"")
        }
    }

    @Test
    fun `two Workouts on one date`() {
        assertRefused(
            BackupProblem.DuplicateDate,
            "\"date\": \"2030-05-14\"" to "\"date\": \"2030-05-12\""
        )
    }

    @Test
    fun `a date or a time that does not exist`() {
        listOf("2030-02-30", "2030-5-14", "2030", "", "+12030-05-14", "-0001-05-14").forEach {
            assertRefused(
                BackupProblem.WrongDate,
                "\"date\": \"2030-05-14\"" to "\"date\": \"$it\""
            )
        }
        val changedAt = "2030-05-14T10:31:40.250Z"
        listOf("2030-05-14T25:31:40Z", "2030-05-14", "", "+900000000-01-01T00:00:00Z").forEach {
            assertRefused(BackupProblem.WrongDate, "\"$changedAt\"" to "\"$it\"")
        }
        assertRefused(BackupProblem.WrongDate, "2030-05-14T19:32:00+09:00" to "2030-05-14T19:32")
    }

    @Test
    fun `values that do not fit to the Exercise`() {
        // One too few, and one too many
        assertRefused(BackupProblem.WrongValues, "\\{\n *\"reps\": 25\n *}".toRegex() to "")
        assertRefused(BackupProblem.WrongValues, "\"reps\": 25\n *}".toRegex() to "$0, {}")
        // Nobody would see it
        assertRefused(BackupProblem.WrongValues, "\"reps\": 25" to "\"reps\": 25, \"speed\": 6.5")
        assertRefused(BackupProblem.WrongValues, "\"reps\": 25" to "\"reps\": 25, \"unit\": \"kg\"")
        // A ticked Set has its reps
        assertRefused(BackupProblem.WrongValues, "\"reps\": 25" to "")
        // 100 of what?
        assertRefused(BackupProblem.WrongValues, "\"unit\": \"lb\"" to "\"weight\": 100")
    }

    @Test
    fun `copies of a Shared Weight that differ`() {
        val second = "\"weight\": 9,\n *\"unit\": \"kg\",\n *\"reps\": 11".toRegex()
        assertRefused(
            BackupProblem.DifferentWeights,
            second to "\"weight\": 10, \"unit\": \"kg\", \"reps\": 11"
        )
        assertRefused(
            BackupProblem.DifferentWeights,
            second to "\"weight\": 9, \"unit\": \"lb\", \"reps\": 11"
        )
        assertRefused(BackupProblem.DifferentWeights, second to "\"reps\": 11")
    }

    @Test
    fun `a negative number`() {
        val numbers = listOf(
            "\"weight\": 62.5",
            "\"reps\": 25",
            "\"seconds\": 60",
            "\"speed\": 6.5",
            "\"incline\": 1"
        )
        numbers.forEach {
            assertRefused(BackupProblem.NegativeNumber, it to it.replace(": ", ": -"))
        }
    }

    @Test
    fun `a number that the app cannot have`() {
        val tooExact = listOf("62.505", "0.001", "1e-999999999")
        val tooLarge = listOf("10000.01", "1000000", "1e999999999", "9".repeat(1_000_000))
        val none = listOf("\"heavy\"", "true", "NaN", "\"\"")
        (tooExact + tooLarge + none).forEach {
            assertRefused(BackupProblem.WrongNumber, "\"weight\": 62.5" to "\"weight\": $it")
            assertRefused(BackupProblem.WrongNumber, "\"speed\": 6.5" to "\"speed\": $it")
        }
        assertRefused(BackupProblem.WrongNumber, "\"incline\": 1" to "\"incline\": 10000")
        assertRefused(
            BackupProblem.WrongNumber,
            "\"unit\": \"lb\"" to "\"unit\": \"lb\", \"weight\": 22046.01"
        )
        assertRefused(BackupProblem.WrongNumber, "\"reps\": 25" to "\"reps\": 10000")
        assertRefused(BackupProblem.WrongNumber, "\"seconds\": 60" to "\"seconds\": 10000")
        assertRefused(BackupProblem.WrongNumber, "\"seconds\": 240" to "\"seconds\": 599995")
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
