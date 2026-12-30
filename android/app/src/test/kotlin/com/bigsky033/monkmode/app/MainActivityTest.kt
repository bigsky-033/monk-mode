package com.bigsky033.monkmode.app

import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.drawable.ColorDrawable
import android.os.LocaleList
import androidx.activity.BackEventCompat
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.core.view.WindowCompat
import com.bigsky033.monkmode.app.theme.DarkColors
import com.bigsky033.monkmode.app.theme.LightColors
import com.bigsky033.monkmode.gymlog.data.Theme
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.setKeyboard
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws real pictures, to compare their colors. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class MainActivityTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    @Config(qualifiers = "en")
    fun `opens every tab in English`() {
        assertTabsOpen("Calendar", "Routines", "Exercises", "Settings")
    }

    @Test
    @Config(qualifiers = "ko")
    fun `opens every tab in Korean`() {
        assertTabsOpen("캘린더", "루틴", "운동", "설정")
    }

    @Test
    @Config(qualifiers = "fr")
    fun `uses English on a phone in any other language`() {
        assertTabsOpen("Calendar", "Routines", "Exercises", "Settings")
    }

    @Test
    fun `uses the first language that the app has on a phone with several languages`() {
        usePhoneLanguages("fr,ko,en")
        assertTabsOpen("캘린더", "루틴", "운동", "설정")

        usePhoneLanguages("fr,en,ko")
        assertTabsOpen("Calendar", "Routines", "Exercises", "Settings")
    }

    @Test
    fun `starts on Calendar`() {
        assertOpen("Calendar")
    }

    @Test
    fun `goes back to Calendar, then leaves the app`() {
        open("Routines")
        open("Settings")

        pressBack()
        assertOpen("Calendar")

        pressBack()
        assertTrue(app.activity.isFinishing)
    }

    @Test
    fun `the screen before is not in sight during a back gesture`() {
        open("Exercises")
        app.waitForIdle()
        val before = picture()

        val back = app.activity.onBackPressedDispatcher
        app.runOnUiThread {
            back.dispatchOnBackStarted(BackEventCompat(0f, 300f, 0f, BackEventCompat.EDGE_LEFT))
            back.dispatchOnBackProgressed(
                BackEventCompat(90f, 300f, 0.5f, BackEventCompat.EDGE_LEFT)
            )
        }
        app.waitForIdle()
        assertContentEquals(before, picture())

        app.runOnUiThread { back.dispatchOnBackCancelled() }
        assertOpen("Exercises")
    }

    /** The upper half, where the Calendar has its days. The other half changes a moment after the tap on a tab. */
    private fun picture(): IntArray {
        val pixels = app.onRoot().captureToImage().toPixelMap().buffer
        return pixels.copyOf(pixels.size / 2)
    }

    @Test
    fun `stays on the tab when Android recreates the screen`() {
        open("Exercises")

        app.activityRule.scenario.recreate()

        assertOpen("Exercises")
    }

    @Test
    fun `a tap right after the keyboard has closed does not open a tab`() {
        app.setKeyboard(isOpen = true)
        app.waitForIdle()
        app.mainClock.autoAdvance = false
        app.setKeyboard(isOpen = false)
        // As fast as the second tap of a double tap on the Done key, which was above the bottom bar
        app.mainClock.advanceTimeBy(200)

        open("Settings")
        app.mainClock.autoAdvance = true
        assertOpen("Calendar")

        app.mainClock.advanceTimeBy(200)
        open("Settings")
        assertOpen("Settings")
    }

    @Test
    @Config(qualifiers = "night")
    fun `starts in the light theme, also on a dark phone`() {
        assertColors(LightColors)
        assertDarkSystemBarIcons(true)
    }

    @Test
    fun `changes to a chosen theme at once, and stays on the tab`() {
        open("Exercises")

        choose(Theme.Dark)

        waitForColors(DarkColors)
        assertDarkSystemBarIcons(false)
        assertOpen("Exercises")
    }

    @Test
    fun `turns dark together with the phone when the theme is the same as the phone`() {
        choose(Theme.SameAsPhone)
        app.waitUntil(WAIT_LIMIT) { nightMode() == AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM }

        // Android does both when the phone turns dark
        RuntimeEnvironment.setQualifiers("+night")
        app.runOnUiThread {
            app.activity.onConfigurationChanged(app.activity.resources.configuration)
        }

        waitForColors(DarkColors)
    }

    /** The qualifiers of Robolectric know only one language. */
    @Suppress("DEPRECATION")
    private fun usePhoneLanguages(tags: String) {
        app.runOnUiThread {
            listOf(Resources.getSystem(), app.activity.application.resources).forEach {
                val phone = Configuration(it.configuration)
                phone.setLocales(LocaleList.forLanguageTags(tags))
                it.updateConfiguration(phone, it.displayMetrics)
            }
        }
        app.activityRule.scenario.recreate()
    }

    private fun choose(theme: Theme) = runBlocking { app.activity.settings.saveTheme(theme) }

    private fun nightMode() = app.runOnIdle { AppCompatDelegate.getDefaultNightMode() }

    private fun waitForColors(expected: ColorScheme) {
        app.waitUntil(WAIT_LIMIT) { windowColor() == expected.background }
        assertColors(expected)
    }

    /** The window has its color from the resources, and the screen on it from the theme in the code. */
    private fun assertColors(expected: ColorScheme) {
        app.waitForIdle()
        assertEquals(expected.background, windowColor())
        assertEquals(expected.background, app.onRoot().captureToImage().toPixelMap()[0, 0])
    }

    private fun windowColor() =
        Color((app.activity.window.decorView.background as ColorDrawable).color)

    private fun assertDarkSystemBarIcons(expected: Boolean) = app.runOnUiThread {
        val window = app.activity.window
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        assertEquals(expected, bars.isAppearanceLightStatusBars)
        assertEquals(expected, bars.isAppearanceLightNavigationBars)
    }

    private fun assertTabsOpen(vararg names: String) = names.forEach { name ->
        open(name)
        assertOpen(name)
    }

    private fun open(tab: String) {
        app.onNode(hasText(tab) and isSelectable()).performClick()
    }

    private fun pressBack() {
        app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }
        app.waitForIdle()
    }

    private fun assertOpen(tab: String) {
        app.onNode(hasText(tab) and isSelectable()).assertIsSelected()
        // Calendar shows a date instead of its name
        if (tab !in listOf("Calendar", "캘린더")) {
            app.onNode(hasText(tab) and isHeading).assertIsDisplayed()
        }
    }

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
}
