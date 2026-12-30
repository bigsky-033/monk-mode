package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class GymLogDatabaseTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val monday = LocalDate.of(2027, 1, 4)

    @Test
    fun `keeps the Exercises when the app is closed`() = runTest {
        val file = File(folder.root, "gym-log.db")
        val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg)

        openDatabase(file).use { CatalogStore(it, WriteQueue()).save(legPress) }

        assertEquals(listOf(legPress), exercisesIn(file))
    }

    @Test
    fun `opens a file of version 1`() = runTest {
        val file = File(folder.root, "gym-log.db")
        createDatabase(
            file,
            version = 1,
            "INSERT INTO exercise VALUES ('1', 0, '', 0)",
            "INSERT INTO exercise_name VALUES ('legpress', '1', 'Leg Press', 1, 0)",
            "INSERT INTO exercise_name VALUES ('레그프레스', '1', '레그 프레스', 0, 1)",
            "INSERT INTO exercise_part VALUES ('1', 0, '', 'WeightAndReps', 'Lb')",
            "INSERT INTO exercise_tag VALUES ('1', '하체')",
            "INSERT INTO workout VALUES ('2027-01-04', 1, 1799085600000, '출장지 헬스장')",
            "INSERT INTO workout_entry VALUES ('2', '2027-01-04', 0, '1', '벤치 낮은 쪽')",
            "INSERT INTO workout_set VALUES ('3', '2', 0, 1, 0, '와이드', '벨트 없이')",
            "INSERT INTO set_value VALUES ('3', 0, 9000, 'Lb', 8, 720, 850, 400, 4100)"
        )

        assertEquals(
            listOf(
                Exercise(
                    id = "1",
                    name = "Leg Press",
                    parts = listOf(Part(ExerciseType.WeightAndReps, WeightUnit.Lb)),
                    aliases = listOf("레그 프레스"),
                    tags = setOf("하체")
                )
            ),
            exercisesIn(file)
        )
        // No Set has all of them. This finds two columns that are swapped.
        val values = PartValues(9_000, WeightUnit.Lb, 8, 720, 850, 400, originalWeight = 4_100)
        val set =
            WorkoutSet("3", listOf(values), performed = true, label = "와이드", note = "벨트 없이")
        val entry = WorkoutEntry("2", "1", listOf(set), note = "벤치 낮은 쪽")
        assertEquals(
            Workout(monday, listOf(entry), finished = true, note = "출장지 헬스장"),
            openDatabase(file).use { workoutsIn(it).observe(monday).first() }
        )
    }

    private fun workoutsIn(database: GymLogDatabase) =
        WorkoutStore(database, WriteQueue(), TestClock())

    private suspend fun exercisesIn(file: File) =
        openDatabase(file).use { CatalogStore(it, WriteQueue()).observeAll().first() }

    private inline fun <T> GymLogDatabase.use(block: (GymLogDatabase) -> T): T = try {
        block(this)
    } finally {
        close()
    }
}
