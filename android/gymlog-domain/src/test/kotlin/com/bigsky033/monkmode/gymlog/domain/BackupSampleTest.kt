package com.bigsky033.monkmode.gymlog.domain

import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The stored file is what the app has written for these Exercises and Workouts. Somebody can have such a file, so it
 * never changes. When this test fails, the format has changed, and that needs a new version with a file of its own.
 */
class BackupSampleTest {
    private val stretching = exercise("ex-1", "스트레칭", ExerciseType.Done)
    private val squat = exercise("ex-2", "백 스쿼트", ExerciseType.WeightAndReps).copy(
        aliases = listOf("바벨 스쿼트", "back squat"),
        tags = setOf("하체", "바벨")
    )
    private val extension = exercise("ex-3", "레그 익스텐션", ExerciseType.WeightAndReps, Lb)
        .copy(fixedNote = "안장 4칸")
    private val curls = Exercise(
        id = "ex-4",
        name = "프리처 컬 + 해머 컬",
        parts = listOf(
            partOf(ExerciseType.WeightAndReps, Kg, "프리처"),
            partOf(ExerciseType.WeightAndReps, Kg, "해머")
        ),
        sharedWeight = true
    )
    private val elliptical = exercise("ex-5", "일립티컬", ExerciseType.Cardio)
    private val airSquat = exercise("ex-6", "에어 스쿼트", ExerciseType.Reps)
    private val wallSit = exercise("ex-7", "월 싯", ExerciseType.Time).copy(hidden = true)

    private val finished = Workout(
        date = LocalDate.of(2030, 5, 12),
        finished = true,
        note = "출장지 헬스장",
        entries = listOf(
            entry(stretching, done(PartValues())),
            entry(
                squat,
                done(PartValues(2500, Kg, reps = 8)).copy(warmUp = true),
                done(PartValues(6250, Kg, reps = 4)).copy(note = "벨트 없이")
            ),
            entry(curls, done(PartValues(900, Kg, reps = 12), PartValues(900, Kg, reps = 11)))
        )
    )
    private val inProgress = Workout(
        date = LocalDate.of(2030, 5, 14),
        entries = listOf(
            entry(elliptical, done(PartValues(seconds = 240, speed = 650, incline = 100))),
            entry(airSquat, done(PartValues(reps = 25)).copy(label = "와이드"))
                .copy(note = "천천히 내려가기"),
            entry(wallSit, done(PartValues(seconds = 60))),
            entry(extension, WorkoutSet("", listOf(PartValues(unit = Lb))))
        )
    )

    @Test
    fun `a Backup looks like the stored file of version 1`() {
        val exercises =
            listOf(stretching, squat, extension, curls, elliptical, airSquat, wallSit)
        val workouts = listOf(
            SavedWorkout(finished, Instant.parse("2030-05-12T10:05:00Z")),
            SavedWorkout(inProgress, Instant.parse("2030-05-14T10:31:40.250Z"))
        )

        val text = encodeBackup(
            Backup(exercises, emptyList(), workouts),
            exportedAt = OffsetDateTime.parse("2030-05-14T19:32:00.123+09:00")
        )

        val stored = File("src/test/resources/backup-version-1.json")
        assertEquals(stored.readText().trimEnd(), text)
    }

    private fun exercise(id: String, name: String, type: ExerciseType, unit: WeightUnit = Kg) =
        Exercise(id, name, listOf(partOf(type, unit)))

    /** The IDs of entries and Sets are not in the file. */
    private fun entry(exercise: Exercise, vararg sets: WorkoutSet) =
        WorkoutEntry("", exercise.id, sets.toList())

    private fun done(vararg values: PartValues) = WorkoutSet("", values.toList(), performed = true)
}
