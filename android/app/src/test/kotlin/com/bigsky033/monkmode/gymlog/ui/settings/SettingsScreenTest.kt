package com.bigsky033.monkmode.gymlog.ui.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import kotlin.test.BeforeTest
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the whole app, with its real settings file. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @BeforeTest
    fun openTab() {
        app.onNode(hasText(app.activity.getString(R.string.tab_settings)) and isSelectable())
            .performClick()
    }

    @Test
    @Config(qualifiers = "en")
    fun `changes the theme in English`() =
        changeTheme("Theme", light = "Light", dark = "Dark", sameAsPhone = "Same as phone")

    @Test
    @Config(qualifiers = "ko")
    fun `changes the theme in Korean`() =
        changeTheme("테마", light = "밝게", dark = "어둡게", sameAsPhone = "휴대폰 설정")

    private fun changeTheme(label: String, light: String, dark: String, sameAsPhone: String) {
        waitForSelected(label, light)

        listOf(dark, sameAsPhone, light).forEach { theme ->
            choose(label, theme)
            waitForSelected(label, theme)
        }
    }

    private fun choose(label: String, option: String) {
        app.onNode(isOption(label, option)).performClick()
    }

    private fun waitForSelected(label: String, option: String) =
        app.waitUntilExactlyOneExists(isOption(label, option) and isSelected())

    /** The label tells apart options with the same text. */
    private fun isOption(label: String, option: String) =
        hasText(option) and isSelectable() and hasParent(hasAnyChild(hasText(label)))
}
