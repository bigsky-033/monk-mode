package com.bigsky033.monkmode.gymlog.ui

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.app.theme.MonkModeTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val LightWing = Color(0xFF2C4159)
private val DarkWing = Color(0xFF4C6684)

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "xxhdpi")
@RunWith(RobolectricTestRunner::class)
class BirdTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private var darkTheme by mutableStateOf(false)
    private var pose by mutableStateOf(BirdPose.Awake)

    @Test
    @Config(qualifiers = "+notnight")
    fun `has the colors of the app's theme on a light phone`() = assertColors()

    @Test
    @Config(qualifiers = "+night")
    fun `has the colors of the app's theme on a dark phone`() = assertColors()

    private fun assertColors() {
        show()
        BirdPose.entries.forEach {
            pose = it
            // There and back, as in the settings
            listOf(false, true, false).forEach { isDark ->
                darkTheme = isDark
                val expected = if (isDark) DarkWing else LightWing
                assertEquals(setOf(expected), colorsOfWings(), "$pose, dark: $isDark")
            }
        }
    }

    @Test
    fun `a screen reader skips it, and it cannot be tapped`() {
        show()
        BirdPose.entries.forEach {
            pose = it
            val isSkipped = SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility)
            app.onNodeWithTag(it.name).assert(isSkipped).assert(hasClickAction().not())
        }
    }

    private fun show() = app.runOnUiThread {
        app.activity.setContent { MonkModeTheme(darkTheme) { Bird(pose) } }
    }

    private fun colorsOfWings(): Set<Color> {
        val pixels = app.onNodeWithTag(pose.name).captureToImage().toPixelMap()
        return (0 until pixels.width).flatMap { x ->
            (0 until pixels.height).map { y -> pixels[x, y] }
        }.toSet() intersect setOf(LightWing, DarkWing)
    }
}
