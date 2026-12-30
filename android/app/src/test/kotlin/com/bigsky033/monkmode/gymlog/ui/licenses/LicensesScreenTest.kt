package com.bigsky033.monkmode.gymlog.ui.licenses

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.LibraryList
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the whole app, with the real list of libraries. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class LicensesScreenTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    @Config(qualifiers = "en")
    fun `lists the libraries in English`() = assertList("Open source licenses", back = "Back")

    @Test
    @Config(qualifiers = "ko")
    fun `lists the libraries in Korean`() = assertList("오픈소스 라이선스", back = "뒤로")

    private fun assertList(title: String, back: String) {
        openLicenses(title)
        val libraries = runBlocking { LibraryList(app.activity).read() }
        assertTrue(libraries.size > 1)
        libraries.forEachIndexed { index, library ->
            app.onNode(hasScrollToNodeAction()).performScrollToIndex(index)
            val name = hasText(library.name.withLineBreaks())
            app.onNode(name and hasText("${library.version} · ${library.license}"))
                .assertIsDisplayed()
        }

        app.onNode(hasContentDescription(back)).performClick()

        waitFor(isHeading() and hasText(text(R.string.tab_settings)))
    }

    @Test
    fun `opens the license of a library, and goes back to the same place in the list`() {
        openLicenses()
        openProtobuf()
        waitFor(hasText("Copyright 2008 Google Inc.  All rights reserved."))
        scrollTo(hasText("THIS SOFTWARE IS PROVIDED", substring = true))

        pressBack()

        waitFor(isHeading() and hasText(text(R.string.licenses)))
        app.onNode(hasText(protobuf)).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "ko")
    fun `marks the text of a license as English for screen readers`() {
        openLicenses()
        openProtobuf()

        val copyright = app.onNode(hasText("Copyright 2008 Google Inc.  All rights reserved."))
            .fetchSemanticsNode().config[SemanticsProperties.Text].single()

        val languages = copyright.spanStyles.map { it.item.localeList?.first()?.language }
        assertEquals(listOf("en"), languages)
    }

    @Test
    fun `opens a license only once when it is tapped twice`() {
        openLicenses()
        scrollTo(hasText(protobuf))
        app.onNode(hasText(protobuf)).performTouchInput { repeat(2) { click() } }
        waitFor(isHeading() and hasText(text(R.string.license)))

        pressBack()

        waitFor(isHeading() and hasText(text(R.string.licenses)))
    }

    @Test
    fun `opens no license when the list itself is opened with two quick taps`() {
        app.onNode(hasText(text(R.string.tab_settings)) and isSelectable()).performClick()
        val link = app.onNode(hasText(text(R.string.licenses))).performScrollTo()
        val place = link.fetchSemanticsNode().boundsInRoot.center

        app.mainClock.autoAdvance = false
        link.performClick()
        // Reading the list takes real time. The clock of the screen is much slower here, so it is still a double tap.
        app.waitUntil(WAIT_LIMIT) {
            app.mainClock.advanceTimeBy(1, ignoreFrameDuration = true)
            app.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty()
        }
        app.onRoot().performTouchInput { click(place) }
        app.mainClock.autoAdvance = true

        app.onNode(isHeading() and hasText(text(R.string.licenses))).assertExists()
    }

    @Test
    fun `goes back only one screen when Back is tapped twice`() {
        openLicenses()
        // At once, and when the list is already there
        listOf(0, 10).forEach { framesBetween ->
            openProtobuf()
            val back = app.onNode(hasContentDescription(text(R.string.back)))
            val place = back.fetchSemanticsNode().boundsInRoot.center

            app.mainClock.autoAdvance = false
            back.performClick()
            repeat(framesBetween) { app.mainClock.advanceTimeByFrame() }
            app.onRoot().performTouchInput { click(place) }
            app.mainClock.autoAdvance = true

            app.onNode(isHeading() and hasText(text(R.string.licenses))).assertExists()
        }
    }

    @Test
    fun `a tap on the list counts as soon as the user is back`() {
        openLicenses()
        openProtobuf()

        // Otherwise it would be the second tap of a double tap
        app.mainClock.advanceTimeBy(300)
        val row = hasText(protobuf) and !isHeading()
        app.mainClock.autoAdvance = false
        pressBack()
        val back = app.mainClock.currentTime
        app.waitUntil(WAIT_LIMIT) {
            app.mainClock.advanceTimeByFrame()
            app.onAllNodes(isHeading() and hasText(protobuf)).fetchSemanticsNodes().isEmpty()
        }
        // It takes a few frames. A fade would take longer, and the license on top would get the tap.
        assertTrue(app.mainClock.currentTime - back < 200)
        app.onNode(row).performTouchInput { click() }
        app.mainClock.autoAdvance = true

        waitFor(isHeading() and hasText(protobuf))
    }

    @Test
    fun `stays on the license when Android recreates the screen`() {
        openLicenses()
        openProtobuf()

        app.activityRule.scenario.recreate()

        waitFor(isHeading() and hasText(protobuf))
        app.onNode(hasText(text(R.string.tab_settings)) and isSelectable()).assertIsSelected()
    }

    @Test
    fun `the Settings tab leads out of a license`() {
        openLicenses()
        openProtobuf()

        app.onNode(hasText(text(R.string.tab_settings)) and isSelectable()).performClick()

        waitFor(isHeading() and hasText(text(R.string.tab_settings)))
    }

    private fun openProtobuf() {
        scrollTo(hasText(protobuf))
        app.onNode(hasText(protobuf)).performClick()
        waitFor(isHeading() and hasText(protobuf))
    }

    private fun pressBack() = app.runOnUiThread {
        app.activity.onBackPressedDispatcher.onBackPressed()
    }

    private fun openLicenses(title: String = text(R.string.licenses)) {
        app.onNode(hasText(text(R.string.tab_settings)) and isSelectable()).performClick()
        app.onNode(hasText(title)).performScrollTo().performClick()
        waitFor(isHeading() and hasText(title))
        waitFor(hasScrollToNodeAction())
    }

    private fun scrollTo(matcher: SemanticsMatcher) {
        app.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int) = app.activity.getString(id)
}

private val protobuf =
    "androidx.datastore:datastore-preferences-external-protobuf".withLineBreaks()
