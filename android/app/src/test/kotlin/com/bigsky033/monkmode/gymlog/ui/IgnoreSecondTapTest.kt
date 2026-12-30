package com.bigsky033.monkmode.gymlog.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.bigsky033.monkmode.app.MainActivity
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(qualifiers = "w360dp-h640dp-mdpi")
@RunWith(RobolectricTestRunner::class)
class IgnoreSecondTapTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private var screen by mutableStateOf("list")
    private var hasFocus by mutableStateOf(true)
    private val tapped = mutableListOf<String>()

    /** Two screens. A tap on the list opens the page. */
    @BeforeTest
    fun show() {
        val window = object : WindowInfo {
            override val isWindowFocused get() = hasFocus
        }
        app.runOnUiThread {
            app.activity.setContent {
                CompositionLocalProvider(LocalWindowInfo provides window) {
                    Box(Modifier.fillMaxSize().ignoreSecondTap(screen)) {
                        Box(
                            Modifier.fillMaxSize().clickable {
                                tapped += screen
                                screen = "page"
                            }
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `the second tap of a double tap does nothing on the next screen`() {
        tap()
        tap()
        assertEquals(listOf("list"), tapped)

        app.mainClock.advanceTimeBy(300)
        tap()
        tap()
        assertEquals(listOf("list", "page", "page"), tapped)
    }

    @Test
    fun `a tap at another place counts at once`() {
        tap(Offset(20f, 20f))
        tap(Offset(300f, 300f))
        assertEquals(listOf("list", "page"), tapped)
    }

    @Test
    fun `a tap counts at once when the user came with Back`() {
        app.runOnIdle { screen = "page" }
        tap()
        assertEquals(listOf("page"), tapped)
    }

    @Test
    fun `the second tap also does nothing when the first one was in a dialog`() {
        app.runOnIdle { hasFocus = false }
        app.runOnIdle { screen = "page" }
        tap()
        // The window has the focus again only a moment after the dialog has closed
        app.runOnIdle { hasFocus = true }
        tap()
        assertEquals(emptyList(), tapped)

        app.mainClock.advanceTimeBy(300)
        tap()
        assertEquals(listOf("page"), tapped)
    }

    @Test
    fun `a tap counts at once after a dialog that has led nowhere`() {
        app.runOnIdle { hasFocus = false }
        app.runOnIdle { hasFocus = true }
        tap()
        assertEquals(listOf("list"), tapped)
    }

    private fun tap(place: Offset = Offset(200f, 200f)) {
        app.waitForIdle()
        app.onRoot().performTouchInput { click(place) }
        app.waitForIdle()
    }
}
