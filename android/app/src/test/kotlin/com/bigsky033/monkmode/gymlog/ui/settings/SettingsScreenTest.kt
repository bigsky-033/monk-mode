package com.bigsky033.monkmode.gymlog.ui.settings

import android.app.LocaleManager
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.lifecycle.Lifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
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

    @Test
    @Config(sdk = [29], qualifiers = "fr")
    fun `changes the language on Android 10, and is English on a French phone`() {
        waitForSelected("Language", "Same as phone")

        choose("Language", "한국어")
        waitForSelected("언어", "한국어")

        choose("언어", "English")
        waitForSelected("Language", "English")

        choose("Language", "Same as phone")
        waitForSelected("Language", "Same as phone")
    }

    @Test
    @Config(sdk = [29], qualifiers = "en")
    fun `the language is still set after a restart on Android 10`() {
        choose("Language", "한국어")
        waitForSelected("언어", "한국어")

        forgetLanguage()
        app.activityRule.scenario.recreate()

        waitForSelected("언어", "한국어")
    }

    @Test
    fun `has the same language as the settings of the phone on Android 13 and newer`() {
        val phone = app.activity.getSystemService(LocaleManager::class.java)
        waitForSelected("Language", "Same as phone")

        choose("Language", "English")
        waitForSelected("Language", "English")
        assertEquals(LocaleList.forLanguageTags("en"), phone.applicationLocales)

        // Leaves the app, and comes back after changing it there
        app.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        phone.applicationLocales = LocaleList.forLanguageTags("ko-KR")
        app.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitForSelected("Language", "한국어")
    }

    /**
     * Before Android 13, AppCompat keeps the language in memory and, if the manifest says so, in a file. After this,
     * it knows only the file, like after a restart. The memory would also reach the next test.
     */
    @AfterTest
    fun forgetLanguage() {
        AppCompatDelegate::class.java.getDeclaredMethod("resetStaticRequestedAndStoredLocales")
            .apply { isAccessible = true }
            .invoke(null)
    }

    private fun choose(label: String, option: String) {
        app.onNode(isOption(label, option)).performClick()
    }

    private fun waitForSelected(label: String, option: String) =
        app.waitUntilExactlyOneExists(isOption(label, option) and isSelected(), WAIT_LIMIT)

    /** The label tells apart options with the same text. */
    private fun isOption(label: String, option: String) =
        hasText(option) and isSelectable() and hasParent(hasAnyChild(hasText(label)))
}
