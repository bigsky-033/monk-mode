package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.tick
import com.bigsky033.monkmode.gymlog.ui.BirdPose
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.birds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
// Texts have their real size
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class BirdAfterFinishTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val squat = newExercise("Air squat", ExerciseType.Reps, WeightUnit.Kg)
    private val calendar by lazy { CalendarOnScreen(app, squat) }

    @Test
    fun `it raises its wings on the message, below the date and its arrows`() {
        finish()

        assertEquals(listOf(BirdPose.Cheering), app.birds())
        assertBelowDate()
    }

    private fun assertBelowDate() {
        val bird = app.onNodeWithTag(BirdPose.Cheering.name).fetchSemanticsNode().boundsInRoot
        val arrow = hasContentDescription(text(R.string.calendar_next_workout))
        val dateEnd = app.onNode(arrow).fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(bird.top >= dateEnd, "The date ends at $dateEnd, and the bird is at $bird")
    }

    @Test
    @Config(qualifiers = "+h640dp", fontScale = 2f)
    fun `is not there when a large text needs the room`() = assertNoBird()

    @Test
    @Config(qualifiers = "+w780dp-h360dp-land")
    fun `is not there on a phone on its side`() = assertNoBird()

    @Test
    @Config(qualifiers = "+h180dp")
    fun `is not there in a window that is too low for the calendar`() = assertNoBird()

    @Test
    @Config(qualifiers = "+h1200dp")
    fun `never covers the date, however high the window is`() = assertNeverCoversDate()

    @Test
    @Config(qualifiers = "+h1200dp", fontScale = 3f)
    fun `never covers the date with a text above the usual maximum`() = assertNeverCoversDate()

    private fun assertNeverCoversDate() {
        var height by mutableStateOf(1200.dp)
        finish { screen -> Box(Modifier.height(height)) { screen() } }
        val withBird = (160..1200 step 20).filter {
            height = it.dp
            app.waitForIdle()
            app.onNodeWithText(text(R.string.finish_done)).assertExists()
            val hasBird = app.birds().isNotEmpty()
            if (hasBird) assertBelowDate()
            hasBird
        }

        assertTrue(withBird.isNotEmpty(), "Never there")
    }

    private fun assertNoBird() {
        finish()

        assertEquals(emptyList(), app.birds())
    }

    private fun finish(window: @Composable (@Composable () -> Unit) -> Unit = { it() }) {
        val workout = Workout(calendar.today).add(squat).let {
            val set = it.entries.single().sets.single().id
            it.changeValue(set, squat.columns.single(), 25).tick(set, squat)
        }
        calendar.show(*workout.entries.toTypedArray())
        calendar.showAgain(window)
        app.runOnIdle { calendar.viewModel.finish() }
        app.waitUntilExactlyOneExists(hasText(text(R.string.finish_done)), WAIT_LIMIT)
    }

    private fun text(id: Int) = app.activity.getString(id)
}
