package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.BirdPose
import com.bigsky033.monkmode.gymlog.ui.birds
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The bird is 212 dp wide and 146 dp high. Here, a dp is a pixel. */
@Config(qualifiers = "+mdpi")
@RunWith(RobolectricTestRunner::class)
class BirdBelowTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private var width by mutableStateOf(360.dp)
    private var content by mutableStateOf(200.dp)
    private var emptyEnd by mutableStateOf(0.dp)
    private var isAllInSight by mutableStateOf(true)
    private var tapsBehind = 0

    private val bird get() = app.onNodeWithTag(BirdPose.Awake.name)

    @Test
    fun `is in the middle of what is empty`() {
        show()

        assertEquals(Rect(74f, 227f, 286f, 373f), bird.fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun `needs enough room, also when that changes`() {
        show()
        content = 254.dp
        assertEquals(254f, bird.fetchSemanticsNode().boundsInRoot.top)

        content = 255.dp
        assertEquals(emptyList(), app.birds())
        // All of it belongs to a longer content
        content = 600.dp
        assertEquals(emptyList(), app.birds())

        content = 300.dp
        emptyEnd = 46.dp
        assertEquals(254f, bird.fetchSemanticsNode().boundsInRoot.top)

        width = 211.dp
        assertEquals(emptyList(), app.birds())
    }

    @Test
    fun `has no room in what long content leaves empty at its end`() {
        show()
        emptyEnd = 300.dp
        content = 399.dp
        assertEquals(listOf(BirdPose.Awake), app.birds())

        // It can go on below the screen
        content = 400.dp
        assertEquals(emptyList(), app.birds())
    }

    @Test
    fun `is not there while a part of the screen is out of sight`() {
        show()
        isAllInSight = false
        assertEquals(emptyList(), app.birds())

        isAllInSight = true
        assertEquals(227f, bird.fetchSemanticsNode().boundsInRoot.top)
    }

    @Test
    fun `a tap goes through it`() {
        show()
        val place = bird.fetchSemanticsNode().boundsInRoot.center
        app.onRoot().performTouchInput { click(place) }

        assertEquals(1, tapsBehind)
    }

    private fun show() {
        app.runOnUiThread {
            app.activity.setContent {
                Box(Modifier.width(width).height(400.dp)) {
                    Box(Modifier.fillMaxSize().clickable { tapsBehind++ })
                    BirdBelow(BirdPose.Awake, emptyEnd, { isAllInSight }) {
                        Box(Modifier.height(content))
                    }
                }
            }
        }
        app.waitForIdle()
    }
}
