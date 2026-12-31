package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class TargetTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
        .copy(fixedNote = "안장 4칸")
    private val airSquat = newExercise("에어 스쿼트", ExerciseType.Reps, WeightUnit.Kg)
    private val calendar by lazy { CalendarOnScreen(app, squat, airSquat) }

    /** With the Target, the note from the Routine, and what an open entry then shows. */
    private fun assertShown(vararg targets: Pair<WorkoutEntry, String>) {
        calendar.show(*targets.map { it.first }.toTypedArray())
        targets.forEach { (entry, text) ->
            app.runOnIdle { calendar.viewModel.open(entry.id) }
            app.waitUntilExactlyOneExists(hasText(text), WAIT_LIMIT)
        }
        // A closed one is one line
        app.onAllNodesWithText(targets.first().second).assertCountEquals(0)
    }

    private fun entry(exercise: Exercise, sets: Int?, reps: String, routineNote: String = "") =
        Workout(calendar.today).add(exercise).entries.single()
            .copy(targetSets = sets, targetReps = reps, routineNote = routineNote)

    @Test
    @Config(qualifiers = "+en")
    fun `an open entry shows the Target, the Fixed Note and the note of the Routine, in English`() =
        assertShown(
            entry(squat, 4, "8–12", "벨트 없이") to "Target 4 × 8–12 · 안장 4칸 · 벨트 없이",
            entry(airSquat, 4, "") to "Target 4 sets",
            entry(airSquat, 1, "") to "Target 1 set",
            entry(airSquat, null, "20–25") to "Target 20–25",
            entry(airSquat, null, "", "벨트 없이") to "벨트 없이"
        )

    @Test
    @Config(qualifiers = "+ko")
    fun `an open entry shows the Target, the Fixed Note and the note of the Routine, in Korean`() =
        assertShown(
            entry(squat, 4, "8–12", "벨트 없이") to "목표 4 × 8–12 · 안장 4칸 · 벨트 없이",
            entry(airSquat, 4, "") to "목표 4세트",
            entry(airSquat, null, "20–25") to "목표 20–25",
            entry(squat, null, "") to "안장 4칸"
        )
}
