package com.bigsky033.monkmode.gymlog.domain

import java.io.File
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class RoutinesInBackupTest {
    private val stretching = exercise("ex-1", "스트레칭", ExerciseType.Done)
    private val bench = exercise("ex-2", "벤치프레스", ExerciseType.WeightAndReps)
    private val airSquat = exercise("ex-3", "에어 스쿼트", ExerciseType.Reps)
    private val wallSit = exercise("ex-4", "월 싯", ExerciseType.Time).copy(hidden = true)

    private val backup = Backup(
        exercises = listOf(stretching, bench, airSquat, wallSit),
        routines = listOf(
            Routine(
                id = "ro-1",
                name = "벤치 데이",
                entries = listOf(
                    RoutineEntry("", stretching.id, targetSets = 1),
                    RoutineEntry("", bench.id, 5, "5"),
                    RoutineEntry("", stretching.id)
                )
            ),
            Routine(
                id = "ro-2",
                name = "맨몸 데이",
                entries = listOf(
                    RoutineEntry("", airSquat.id, 4, "20–25", "천천히 내려가기"),
                    RoutineEntry("", wallSit.id, targetReps = "45–60")
                )
            ),
            Routine("ro-3", "벤치 데이")
        ),
        workouts = emptyList()
    )
    private val madeAt = OffsetDateTime.parse("2030-05-14T19:32:00+09:00")

    /** Like the one of [BackupSampleTest], it never changes. */
    private val stored =
        File("src/test/resources/backup-version-1-routines.json").readText().trimEnd()

    @Test
    fun `Routines look like the ones in the stored file of version 1`() {
        assertEquals(stored, encodeBackup(backup, madeAt))
    }

    @Test
    fun `reads all Routines in the stored file, in their order`() {
        val decoded = assertIs<DecodedBackup.Complete>(decode(stored))

        assertEquals(
            DecodedBackup.Complete(backup, madeAt),
            decoded.copy(decoded.backup.asInFile())
        )
        val ids = decoded.backup.routines.flatMap { it.entries }.map { it.id }
        assertEquals(5, (ids - "").toSet().size)
    }

    @Test
    fun `a Routine with an Exercise that is missing`() {
        assertRefused(
            BackupProblem.MissingExercise,
            "\"exerciseId\": \"ex-2\"",
            "\"exerciseId\": \"ex-5\""
        )
    }

    @Test
    fun `a Routine without a name`() {
        assertRefused(BackupProblem.MissingName, "\"맨몸 데이\"", "\"\"")
        assertRefused(BackupProblem.MissingName, "\"맨몸 데이\"", "\" \\n\"")
    }

    @Test
    fun `a number of Sets that the app cannot have`() {
        val sets = "\"targetSets\": 5"
        assertRefused(BackupProblem.NegativeNumber, sets, "\"targetSets\": -5")
        assertRefused(BackupProblem.NoTargetSets, sets, "\"targetSets\": 0")
        assertRefused(BackupProblem.WrongNumber, sets, "\"targetSets\": 100")
        assertIs<DecodedBackup.Complete>(decode(stored.replaceOnce(sets, "\"targetSets\": 99")))
        listOf("5.5", "\"5–6\"", "99999999999", "true").forEach {
            assertRefused(BackupProblem.Damaged, sets, "\"targetSets\": $it")
        }
    }

    @Test
    fun `a Routine that cannot be right`() {
        assertRefused(BackupProblem.Damaged, "\"id\": \"ro-2\"", "\"id\": \"ro-1\"")
        // Something is missing, and nobody knows what it was
        assertRefused(BackupProblem.Damaged, "\"id\": \"ro-2\",", "")
        assertRefused(BackupProblem.Damaged, "\"name\": \"맨몸 데이\",", "")
        assertRefused(BackupProblem.Damaged, "\"exerciseId\": \"ex-3\",", "")
        assertRefused(BackupProblem.Damaged, "\"targetReps\": \"20–25\",", "")
        assertRefused(BackupProblem.Damaged, ",\n          \"note\": \"천천히 내려가기\"", "")
    }

    private fun assertRefused(problem: BackupProblem, old: String, new: String) =
        assertEquals(DecodedBackup.Refused(problem), decode(stored.replaceOnce(old, new)), new)

    private fun decode(text: String) = decodeBackup { text.byteInputStream() }

    private fun exercise(id: String, name: String, type: ExerciseType) =
        Exercise(id, name, listOf(partOf(type, WeightUnit.Kg)))
}
