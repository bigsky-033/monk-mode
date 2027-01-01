package com.bigsky033.monkmode.gymlog.domain

import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** The stored file is what a spreadsheet and an AI agent get. */
class TableSampleTest {
    private val stretching = exercise("ex-1", "스트레칭", ExerciseType.Done)
    private val squat = exercise("ex-2", "백 스쿼트", ExerciseType.WeightAndReps)
        .copy(tags = setOf("하체", "바벨"), aliases = listOf("back squat"))
    private val extension = exercise("ex-3", "레그 익스텐션", ExerciseType.WeightAndReps, Lb)
        .copy(tags = setOf("하체", "머신"), fixedNote = "안장 4칸")
    private val curls = Exercise(
        id = "ex-4",
        name = "프리처 컬 + 해머 컬",
        parts = listOf(
            partOf(ExerciseType.WeightAndReps, Kg, "프리처"),
            partOf(ExerciseType.WeightAndReps, Kg, "해머")
        ),
        sharedWeight = true,
        tags = setOf("팔", "덤벨")
    )
    private val elliptical = exercise("ex-5", "일립티컬", ExerciseType.Cardio)
    private val airSquat = exercise("ex-6", "에어 스쿼트", ExerciseType.Reps)
    private val wallSit = exercise("ex-7", "월 싯", ExerciseType.Time).copy(hidden = true)
    private val squatDay = Routine("ro-1", "스쿼트 데이")

    private val finished = Workout(
        date = LocalDate.of(2030, 5, 12),
        finished = true,
        note = "출장지 헬스장",
        entries = listOf(
            entry(stretching, done(PartValues())).copy(routineId = squatDay.id),
            entry(
                squat,
                done(PartValues(2500, Kg, reps = 8)).copy(warmUp = true),
                done(PartValues(6250, Kg, reps = 5)),
                done(PartValues(6250, Kg, reps = 4)).copy(note = "벨트 없이")
            ).copy(routineId = squatDay.id, note = "안장 4칸, \"벤치 낮은 쪽\"\n천천히 내려가기"),
            entry(extension, done(PartValues(6500, Lb, reps = 20))),
            entry(
                curls,
                done(PartValues(900, Kg, reps = 12), PartValues(900, Kg, reps = 12)),
                done(PartValues(900, Kg, reps = 11), PartValues(900, Kg, reps = 12))
            )
        )
    )
    private val inProgress = Workout(
        date = LocalDate.of(2030, 5, 14),
        entries = listOf(
            entry(
                elliptical,
                done(PartValues(seconds = 180, speed = 600, incline = 100)).copy(label = "준비"),
                done(PartValues(seconds = 240, speed = 650, incline = 100)).copy(label = "정리")
            ),
            entry(airSquat, done(PartValues(reps = 25)).copy(label = "와이드")),
            entry(
                wallSit,
                done(PartValues(seconds = 60)),
                WorkoutSet("", listOf(PartValues(seconds = 50)))
            )
        )
    )

    @Test
    fun `a Table Export looks like the stored file`() {
        val log = Backup(
            exercises = listOf(stretching, squat, extension, curls, elliptical, airSquat, wallSit),
            routines = listOf(squatDay),
            workouts = listOf(inProgress, finished).map { SavedWorkout(it, Instant.EPOCH) }
        )

        val text = encodeTable(log)

        val stored = File("src/test/resources/table-export.csv")
        assertEquals(stored.readText(), text)
        // Excel needs these three bytes to read Korean text
        val firstBytes = stored.readBytes().take(3).map { it.toUByte().toInt() }
        assertEquals(listOf(0xEF, 0xBB, 0xBF), firstBytes)
    }

    private fun exercise(id: String, name: String, type: ExerciseType, unit: WeightUnit = Kg) =
        Exercise(id, name, listOf(partOf(type, unit)))

    private fun entry(exercise: Exercise, vararg sets: WorkoutSet) =
        WorkoutEntry("", exercise.id, sets.toList())

    private fun done(vararg values: PartValues) = WorkoutSet("", values.toList(), performed = true)
}
