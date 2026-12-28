package com.bigsky033.monkmode.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MainActivityTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun `starts and shows its name`() {
        app.onNodeWithText("Monk Mode").assertIsDisplayed()
    }
}
