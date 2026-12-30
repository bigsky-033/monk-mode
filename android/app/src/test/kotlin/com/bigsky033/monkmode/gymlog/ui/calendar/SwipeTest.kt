package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.app.MainActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Which movements count as a swipe. On this screen, one dp is one pixel. */
@RunWith(RobolectricTestRunner::class)
class SwipeTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val swipes = mutableListOf<String>()
    private var taps = 0
    private var scrolled = { 0 }

    @Test
    fun `a finger that goes sideways and is lifted is a swipe, but no tap on what is below it`() {
        move(100 to 0)
        move(-100 to 0)
        // A thumb goes in a curve
        move(20 to 2, 40 to 8, 40 to 15)

        assertEquals(listOf("right", "left", "right"), swipes)
        assertEquals(0, taps)
        assertEquals(0, scrolled())
    }

    @Test
    fun `a short way is no swipe`() {
        move(70 to 0)
        move(60 to 0, 60 to 0, -60 to 0)

        assertEquals(emptyList(), swipes)
    }

    @Test
    fun `a finger that scrolls never swipes, however far it goes sideways after that`() {
        move(0 to -30, -150 to 0)
        assertTrue(scrolled() > 0)
        move(5 to -40, 10 to -60)
        assertTrue(scrolled() > 100)
        move(100 to -100)

        assertEquals(emptyList(), swipes)
    }

    @Test
    fun `a finger that goes sideways and more than half as far up scrolls`() {
        move(120 to -65)

        assertEquals(emptyList(), swipes)
        assertTrue(scrolled() > 0)
    }

    @Test
    fun `a scroll may begin a little sideways`() {
        move(12 to 0, 0 to -60)

        assertEquals(emptyList(), swipes)
        assertTrue(scrolled() > 40)
    }

    @Test
    fun `it is no swipe when Android takes the finger away, such as for Back`() {
        show()
        app.onRoot().performTouchInput {
            down(Offset(1f, 200f))
            moveBy(Offset(100f, 0f))
            cancel()
        }

        assertEquals(emptyList(), swipes)
    }

    @Test
    fun `two fingers are no swipe`() {
        show()
        app.onRoot().performTouchInput {
            down(0, center)
            down(1, center + Offset(0f, 50f))
            moveBy(0, Offset(100f, 0f))
            moveBy(1, Offset(100f, 0f))
            up(0)
            up(1)
        }

        assertEquals(emptyList(), swipes)
    }

    @Test
    fun `a tap still reaches what is below it`() {
        move(3 to 2)

        assertEquals(1, taps)
        assertEquals(emptyList(), swipes)
    }

    /** One finger that goes these ways, one after the other. */
    private fun move(vararg ways: Pair<Int, Int>) {
        if (!isShown) show()
        app.onRoot().performTouchInput {
            down(center)
            ways.forEach { (x, y) -> moveSlowlyBy(Offset(x.toFloat(), y.toFloat())) }
            up()
        }
        app.waitForIdle()
    }

    private fun TouchInjectionScope.moveSlowlyBy(way: Offset) = repeat(10) { moveBy(way / 10f) }

    private var isShown = false

    /** Something high that can be tapped and scrolled. */
    private fun show() {
        isShown = true
        app.runOnUiThread { app.activity.setContent { Page() } }
    }

    @Composable
    private fun Page() {
        val scroll = rememberScrollState()
        scrolled = { scroll.value }
        Box(
            Modifier.size(300.dp, 400.dp)
                .onSwipe(onLeft = { swipes += "left" }, onRight = { swipes += "right" })
        ) {
            Column(Modifier.verticalScroll(scroll)) {
                Box(Modifier.fillMaxWidth().height(2_000.dp).clickable { taps++ })
            }
        }
    }
}
