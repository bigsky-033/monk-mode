package com.bigsky033.monkmode.gymlog.domain

import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class WeightAndTimeInBackupTest {
    private val plank =
        Exercise("ex-1", "플랭크", listOf(partOf(ExerciseType.WeightAndTime, Kg)))
    private val superset = Exercise(
        id = "ex-2",
        name = "슈러그 + 월 싯",
        parts = listOf(
            partOf(ExerciseType.WeightAndReps, Lb, "슈러그"),
            partOf(ExerciseType.WeightAndTime, Lb, "월 싯")
        ),
        sharedWeight = true
    )
    private val finished = Workout(
        date = LocalDate.of(2030, 5, 12),
        finished = true,
        entries = listOf(
            entry(
                plank,
                // From before it had a weight
                done(PartValues(unit = Kg, seconds = 60)).copy(note = "천천히"),
                done(PartValues(750, Kg, seconds = 45))
            ),
            entry(
                superset,
                done(PartValues(3500, Lb, reps = 15), PartValues(3500, Lb, seconds = 50))
            )
        )
    )
    private val inProgress = Workout(
        date = LocalDate.of(2030, 5, 14),
        entries = listOf(entry(plank, WorkoutSet("", listOf(PartValues(1000, Lb)))))
    )
    private val backup = Backup(
        exercises = listOf(plank, superset),
        routines = emptyList(),
        workouts = listOf(
            SavedWorkout(finished, Instant.parse("2030-05-12T10:05:00Z")),
            SavedWorkout(inProgress, Instant.parse("2030-05-14T10:31:40.250Z"))
        )
    )
    private val madeAt = OffsetDateTime.parse("2030-05-14T19:32:00+09:00")

    /** Like the one of [BackupSampleTest], it never changes. */
    private val stored =
        File("src/test/resources/backup-version-1-weight-time.json").readText().trimEnd()

    @Test
    fun `weights and times look like the ones in the stored file of version 1`() {
        assertEquals(stored, encodeBackup(backup, madeAt))
    }

    @Test
    fun `reads every weight and every time in the stored file`() {
        val decoded = assertIs<DecodedBackup.Complete>(decode(stored))

        assertEquals(
            DecodedBackup.Complete(backup, madeAt),
            decoded.copy(decoded.backup.asInFile())
        )
    }

    @Test
    fun `a Performed Set needs its time, but not its weight`() {
        val time = ",\n                  \"seconds\": 45"
        assertRefused(BackupProblem.WrongValues, time, "")
        assertRefused(BackupProblem.WrongValues, time, "$time,\n\"reps\": 12")
        val weight = "\"weight\": 7.5,"
        assertIs<DecodedBackup.Complete>(decode(stored.replaceOnce(weight, "")))
    }

    @Test
    fun `a Shared Weight is the same next to the reps and next to the time`() {
        val nextToTime = "\"weight\": 35,\n                  \"unit\": \"lb\",\n" +
            "                  \"seconds\""
        assertRefused(BackupProblem.DifferentWeights, nextToTime, nextToTime.replace("35", "30"))
    }

    private fun assertRefused(problem: BackupProblem, old: String, new: String) =
        assertEquals(DecodedBackup.Refused(problem), decode(stored.replaceOnce(old, new)), new)

    private fun decode(text: String) = decodeBackup { text.byteInputStream() }

    /** The IDs of entries and Sets are not in the file. */
    private fun entry(exercise: Exercise, vararg sets: WorkoutSet) =
        WorkoutEntry("", exercise.id, sets.toList())

    private fun done(vararg values: PartValues) = WorkoutSet("", values.toList(), performed = true)
}
