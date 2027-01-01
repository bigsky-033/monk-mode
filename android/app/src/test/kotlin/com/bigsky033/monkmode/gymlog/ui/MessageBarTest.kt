package com.bigsky033.monkmode.gymlog.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@Config(qualifiers = "en")
@RunWith(RobolectricTestRunner::class)
class MessageBarTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    // Any two texts of the app
    private val first = Message(R.string.not_saved, undo = { })
    private val second = Message(R.string.not_saved_text, undo = { })

    private val finished = Message(R.string.finish_done, undo = { })

    private var message by mutableStateOf<Message?>(null)
    private var isInFront by mutableStateOf(true)
    private var hasRoomForBird: (Float) -> Boolean = { true }
    private var patience: AccessibilityManager? = null
    private val undone = mutableListOf<Message>()
    private var tapsBehind = 0

    @Test
    fun `goes away after a few seconds`() {
        show(first)
        app.mainClock.advanceTimeBy(5_500)
        assertShown("Not saved", 1)

        app.mainClock.advanceTimeBy(1_000)
        assertShown("Not saved", 0)
        assertEquals(null, message)
    }

    @Test
    fun `without Undo, it is shorter`() {
        show(Message(R.string.not_saved))
        app.mainClock.advanceTimeBy(2_000)
        assertShown("Not saved", 1)

        app.mainClock.advanceTimeBy(500)
        assertShown("Not saved", 0)
    }

    @Test
    fun `the same text again is a new message, with its own time`() {
        show(Message(R.string.not_saved))
        app.mainClock.advanceTimeBy(2_000)
        app.runOnUiThread { message = Message(R.string.not_saved) }
        app.waitForIdle()
        app.mainClock.advanceTimeBy(2_000)

        assertShown("Not saved", 1)
    }

    @Test
    fun `its time waits while something is in front of it`() {
        show(first)
        app.mainClock.advanceTimeBy(5_500)
        app.runOnUiThread { isInFront = false }
        app.waitForIdle()
        app.mainClock.advanceTimeBy(60_000)
        assertEquals(first, message)

        app.runOnUiThread { isInFront = true }
        app.waitForIdle()
        app.mainClock.advanceTimeBy(5_500)
        assertEquals(first, message)
        app.mainClock.advanceTimeBy(1_000)
        assertEquals(null, message)
    }

    @Test
    fun `stays longer when the phone is set so, above all with Undo`() {
        patience = object : AccessibilityManager {
            override fun calculateRecommendedTimeoutMillis(
                originalTimeoutMillis: Long,
                containsIcons: Boolean,
                containsText: Boolean,
                containsControls: Boolean
            ): Long {
                assertTrue(containsText)
                return if (containsControls) 60_000 else 30_000
            }
        }
        show(Message(R.string.not_saved))
        app.mainClock.advanceTimeBy(29_000)
        assertShown("Not saved", 1)
        app.runOnUiThread { message = first }
        app.waitForIdle()
        app.mainClock.advanceTimeBy(59_000)
        assertEquals(first, message)
        app.mainClock.advanceTimeBy(2_000)
        assertEquals(null, message)
    }

    @Test
    fun `a new message has its own few seconds`() {
        show(first)
        app.mainClock.advanceTimeBy(5_500)
        app.runOnUiThread { message = second }
        app.waitForIdle()
        app.mainClock.advanceTimeBy(5_500)

        assertEquals(second, message)
        assertShown("Not saved", 0)
    }

    @Test
    fun `the second of two quick taps on Undo does nothing, also not to what is behind it`() {
        show(first)
        val place = app.onNodeWithText("Undo").fetchSemanticsNode().boundsInRoot.center

        app.mainClock.autoAdvance = false
        tap(place)
        app.mainClock.advanceTimeByFrame()
        app.mainClock.advanceTimeByFrame()
        assertShown("Undo", 0)
        tap(place)
        assertEquals(listOf(first), undone)
        assertEquals(0, tapsBehind)

        app.mainClock.advanceTimeBy(1_000)
        tap(place)
        assertEquals(1, tapsBehind)
    }

    @Test
    fun `offers Undo only when there is something to undo`() {
        show(Message(R.string.not_saved))

        assertShown("Not saved", 1)
        assertShown("Undo", 0)
    }

    @Test
    fun `a screen reader says it at once, and Undo is large enough to tap`() {
        show(first)

        val isAnnounced =
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        app.onNode(isAnnounced and hasAnyDescendant(hasText("Not saved"))).assertExists()
        app.onNodeWithText("Undo").assertHeightIsAtLeast(48.dp)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "ko-w360dp", fontScale = 2f)
    fun `the lines of a large text do not touch the edge`() {
        show(second)

        val bar = bar()
        val text = app.onNodeWithText("변경한 내용이", substring = true).fetchSemanticsNode().boundsInRoot
        assertTrue(text.height > 60, "Only ${text.height} high")
        assertEquals(12f, text.top - bar.top)
        assertEquals(12f, bar.bottom - text.bottom)
    }

    @Test
    fun `only a finished Workout has the bird, which leaves with the message`() {
        show(first)
        assertEquals(emptyList(), app.birds())
        val bar = bar()

        app.runOnUiThread { message = finished }
        app.waitForIdle()
        assertEquals(listOf(BirdPose.Cheering), app.birds())
        assertEquals(bar.height, bar().height)
        app.mainClock.advanceTimeBy(5_500)
        assertEquals(finished, message)

        // At once, and not only when the bar takes no taps any more
        app.mainClock.autoAdvance = false
        app.runOnUiThread { message = null }
        app.waitForIdle()
        repeat(2) { app.mainClock.advanceTimeByFrame() }
        assertEquals(emptyList(), app.birds())
    }

    @Test
    fun `the bird sits on the bar, and every tap goes through it`() {
        show(finished)
        val bird = bird()
        val bar = bar()
        // Only its feet are behind the bar
        assertEquals(9f, bird.bottom - bar.top)

        tap(bird.center)
        assertEquals(1, tapsBehind)
        assertEquals(finished, message)

        tap(Offset(bird.right - 10, bar.top + 4))
        assertEquals(listOf(finished), undone)
    }

    @Test
    fun `without enough room, there is no bird`() {
        hasRoomForBird = { false }
        show(finished)

        assertShown("Workout finished", 1)
        assertEquals(emptyList(), app.birds())
    }

    @Test
    fun `it asks for the room with the top of the bird`() {
        val asked = mutableListOf<Float>()
        hasRoomForBird = { asked.add(it) }
        show(finished)

        assertEquals(setOf(bird().top), asked.toSet())
    }

    private val isBar = SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle)

    private fun bar() = app.onNode(isBar).fetchSemanticsNode().boundsInRoot

    private fun bird() = app.onNodeWithTag(BirdPose.Cheering.name).fetchSemanticsNode().boundsInRoot

    private val window = object : WindowInfo {
        override val isWindowFocused get() = isInFront
    }

    private fun assertShown(text: String, count: Int) {
        app.onAllNodesWithText(text).assertCountEquals(count)
    }

    private fun tap(place: Offset) = app.onRoot().performTouchInput { click(place) }

    private fun show(shown: Message) {
        app.runOnUiThread {
            message = shown
            app.activity.setContent {
                Box {
                    Box(Modifier.fillMaxSize().clickable { tapsBehind++ })
                    CompositionLocalProvider(
                        LocalWindowInfo provides window,
                        LocalAccessibilityManager provides patience
                    ) {
                        MessageBar(
                            message = message,
                            onUndo = {
                                undone += it
                                message = null
                            },
                            onTimeout = { message = null },
                            modifier = Modifier.align(Alignment.BottomCenter),
                            hasRoomForBird = { top -> hasRoomForBird(top) }
                        )
                    }
                }
            }
        }
        app.waitForIdle()
    }
}
