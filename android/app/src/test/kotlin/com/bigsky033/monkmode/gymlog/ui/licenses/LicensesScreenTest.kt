package com.bigsky033.monkmode.gymlog.ui.licenses

import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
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
        scrollTo(hasText(protobuf))
        app.onNode(hasText(protobuf)).assertExists()

        app.onNode(hasContentDescription(back)).performClick()

        waitFor(isHeading() and hasText(text(R.string.tab_settings)))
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
