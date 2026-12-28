package com.bigsky033.monkmode.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
    fun `stays on the tab when Android recreates the screen`() {
        open("Exercises")

        app.activityRule.scenario.recreate()

        assertOpen("Exercises")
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
        app.onNode(hasText(tab) and isHeading).assertIsDisplayed()
    }

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
}
