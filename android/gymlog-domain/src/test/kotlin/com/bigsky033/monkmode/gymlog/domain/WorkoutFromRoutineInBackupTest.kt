package com.bigsky033.monkmode.gymlog.domain

import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class WorkoutFromRoutineInBackupTest {
    private val airSquat = exercise("ex-1", "에어 스쿼트", ExerciseType.Reps)
    private val wallSit = exercise("ex-2", "월 싯", ExerciseType.Time)
    private val routine = Routine(
        id = "ro-1",
        name = "맨몸 데이",
        // It was changed after the Workout
        entries = listOf(RoutineEntry("", airSquat.id, 5, "20–25"))
    )

    private val finished = Workout(
        date = LocalDate.of(2030, 5, 12),
        finished = true,
        entries = listOf(
            entry(airSquat, done(PartValues(reps = 25))).copy(
                note = "출장지 헬스장",
                routineId = routine.id,
                targetSets = 4,
                targetReps = "20–25",
                routineNote = "천천히 내려가기"
            ),
            entry(wallSit, done(PartValues(seconds = 60)))
        )
    )
    private val inProgress = Workout(
        date = LocalDate.of(2030, 5, 14),
        entries = listOf(
            entry(wallSit, WorkoutSet("", listOf(PartValues())))
                .copy(routineId = routine.id, targetReps = "45–60"),
            // Its Routine was deleted
            entry(airSquat, WorkoutSet("", listOf(PartValues()))).copy(targetSets = 4)
        )
    )
    private val backup = Backup(
        exercises = listOf(airSquat, wallSit),
        routines = listOf(routine),
        workouts = listOf(
            SavedWorkout(finished, Instant.parse("2030-05-12T10:05:00Z")),
            SavedWorkout(inProgress, Instant.parse("2030-05-14T10:31:40.250Z"))
        )
    )
    private val madeAt = OffsetDateTime.parse("2030-05-14T19:32:00+09:00")

    /** Like the one of [BackupSampleTest], it never changes. */
    private val stored =
        File("src/test/resources/backup-version-1-from-routine.json").readText().trimEnd()

    @Test
    fun `a Workout from a Routine looks like the ones in the stored file of version 1`() {
        assertEquals(stored, encodeBackup(backup, madeAt))
    }

    @Test
    fun `reads the Routine, the Target and the note of every entry in the stored file`() {
        assertEquals(backup, decodeWithoutIds(stored))
    }

    @Test
    fun `without its Routine, a Workout only loses the link`() {
        val file = stored.replaceOnce("\"id\": \"ro-1\"", "\"id\": \"ro-2\"")

        val withoutLink = backup.workouts.map { saved ->
            val entries = saved.workout.entries.map { it.copy(routineId = null) }
            saved.copy(workout = saved.workout.copy(entries = entries))
        }
        assertEquals(withoutLink, decodeWithoutIds(file).workouts)
    }

    @Test
    fun `a number of Sets that the app cannot have`() {
        val sets = "\"targetSets\": 4,\n          \"targetReps\": \"\""
        fun file(number: String) = stored.replaceOnce(sets, sets.replace("4", number))

        assertIs<DecodedBackup.Complete>(decode(file("99")))
        val problems = mapOf(
            "-4" to BackupProblem.NegativeNumber,
            "0" to BackupProblem.NoTargetSets,
            "100" to BackupProblem.WrongNumber,
            "4.5" to BackupProblem.Damaged,
            "99999999999" to BackupProblem.Damaged
        )
        problems.forEach { (number, problem) ->
            assertEquals(DecodedBackup.Refused(problem), decode(file(number)), number)
        }
    }

    @Test
    fun `an entry without its two texts is damaged`() {
        listOf("\"targetReps\": \"45–60\",", "\"routineNote\": \"천천히 내려가기\",").forEach {
            val file = stored.replaceOnce(it, "")
            assertEquals(DecodedBackup.Refused(BackupProblem.Damaged), decode(file), it)
        }
    }

    private fun decodeWithoutIds(text: String) =
        assertIs<DecodedBackup.Complete>(decode(text)).backup.asInFile()

    private fun decode(text: String) = decodeBackup { text.byteInputStream() }

    private fun exercise(id: String, name: String, type: ExerciseType) =
        Exercise(id, name, listOf(partOf(type, WeightUnit.Kg)))

    /** The IDs of entries and Sets are not in the file. */
    private fun entry(exercise: Exercise, set: WorkoutSet) =
        WorkoutEntry("", exercise.id, listOf(set))

    private fun done(values: PartValues) = WorkoutSet("", listOf(values), performed = true)
}
