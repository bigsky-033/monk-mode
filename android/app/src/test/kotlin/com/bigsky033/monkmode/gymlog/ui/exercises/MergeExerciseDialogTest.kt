package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.activity.compose.setContent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "en")
@RunWith(RobolectricTestRunner::class)
class MergeExerciseDialogTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private var confirmed = 0

    @Test
    fun `names both, and says what happens and that it cannot be undone`() {
        show(exercise("Barbell squat"), exercise("Back squat"))

        app.onNodeWithText("Merge “Barbell squat” into “Back squat”?").assertIsDisplayed()
        app.onNodeWithText(
            "All sets, names, tags and the fixed note of “Barbell squat” move to “Back squat”, " +
                "and you cannot undo this."
        ).assertIsDisplayed()
        app.onNodeWithText("The parts stay in their order:").assertDoesNotExist()
    }

    @Test
    fun `says which Part becomes which, when their names differ`() {
        val removed = superset("Preacher + Hammer", "Preacher curl", "Hammer")
        show(removed, superset("Preacher curl + Hammer curl", "Preacher", "Hammer"))

        app.onNodeWithText("Preacher curl → Preacher").assertIsDisplayed()
        app.onNodeWithText("Hammer → Hammer").assertIsDisplayed()
    }

    @Test
    fun `does not say it when only the spelling differs`() {
        val removed = superset("Preacher + Hammer", "Preacher", "Hammer")
        show(removed, superset("Preacher curl + Hammer curl", "preacher", "HAMMER"))

        app.onNodeWithText("The parts stay in their order:").assertDoesNotExist()
    }

    @Test
    fun `the second tap of a double tap on an Exercise does not confirm it`() {
        app.mainClock.autoAdvance = false
        setContent(exercise("Barbell squat"), exercise("Back squat"))
        waitByHand("Merge")

        app.onNodeWithText("Merge").performClick()
        app.mainClock.advanceTimeBy(100)
        assertEquals(0, confirmed)

        app.mainClock.advanceTimeBy(1_000)
        app.onNodeWithText("Merge").performClick()
        app.mainClock.advanceTimeBy(100)
        assertEquals(1, confirmed)
    }

    /** Nothing else moves the clock when it does not go on by itself. */
    private fun waitByHand(text: String) {
        val node = app.onAllNodes(hasText(text))
        app.waitUntil(WAIT_LIMIT) {
            app.mainClock.advanceTimeByFrame()
            node.fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun show(removed: Exercise, into: Exercise) {
        setContent(removed, into)
        app.waitUntilExactlyOneExists(hasText("Merge"), WAIT_LIMIT)
    }

    private fun setContent(removed: Exercise, into: Exercise) = app.runOnUiThread {
        app.activity.setContent {
            MergeExerciseDialog(removed, into, onConfirm = { confirmed++ }, onClose = {})
        }
    }

    private fun exercise(name: String) =
        newExercise(name, ExerciseType.WeightAndReps, WeightUnit.Kg)

    private fun superset(name: String, vararg parts: String) =
        newSuperset(name, parts.map { partOf(ExerciseType.WeightAndReps, WeightUnit.Kg, it) })
}
