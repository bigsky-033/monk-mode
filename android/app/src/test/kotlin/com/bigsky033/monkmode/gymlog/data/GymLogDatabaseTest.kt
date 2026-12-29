package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class GymLogDatabaseTest {
    @get:Rule
    val folder = TemporaryFolder()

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
            "INSERT INTO exercise_part VALUES ('1', 0, '', 'WeightAndReps', 'Lb')"
        )

        assertEquals(
            listOf(
                Exercise("1", "Leg Press", listOf(Part(ExerciseType.WeightAndReps, WeightUnit.Lb)))
            ),
            exercisesIn(file)
        )
    }

    private suspend fun exercisesIn(file: File) =
        openDatabase(file).use { CatalogStore(it, WriteQueue()).observeAll().first() }

    private inline fun <T> GymLogDatabase.use(block: (GymLogDatabase) -> T): T = try {
        block(this)
    } finally {
        close()
    }
}
