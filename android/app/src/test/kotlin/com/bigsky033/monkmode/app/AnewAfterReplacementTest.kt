package com.bigsky033.monkmode.app

import androidx.activity.compose.setContent
import androidx.compose.material3.TextField
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performTextInput
import kotlin.test.BeforeTest
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AnewAfterReplacementTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    /** The app from its start until Android ends it. At first, it does not know the number. */
    private class Process(kept: Map<String, List<Any?>>?) {
        val registry = SaveableStateRegistry(kept, canBeSaved = { true })
        var replacements by mutableStateOf<Int?>(null)
    }

    private var process by mutableStateOf<Process?>(Process(kept = null))
    private val field get() = app.onNode(hasSetTextAction())

    @BeforeTest
    fun start() = app.runOnUiThread {
        app.activity.setContent {
            process?.let {
                CompositionLocalProvider(LocalSaveableStateRegistry provides it.registry) {
                    AnewAfterReplacement(it.replacements) {
                        var text by rememberSaveable { mutableStateOf("") }
                        TextField(text, onValueChange = { text = it })
                    }
                }
            }
        }
    }

    @Test
    fun `a new start does not wait for the number, and loses nothing when it comes`() {
        field.performTextInput("Back squat")

        know(3)

        field.assert(hasText("Back squat"))
    }

    @Test
    fun `starts anew with every replacement`() {
        know(3)
        field.performTextInput("Back squat")
        know(4)
        field.assert(hasText(""))

        field.performTextInput("Wall sit")
        know(5)
        field.assert(hasText(""))
    }

    @Test
    fun `shows what Android has kept only when the number is still the same`() {
        know(3)
        field.performTextInput("Back squat")

        endAndRestart()
        field.assertDoesNotExist()
        know(3)
        field.assert(hasText("Back squat"))

        endAndRestart()
        know(4)
        field.assert(hasText(""))
    }

    private fun know(replacements: Int) =
        app.runOnIdle { checkNotNull(process).replacements = replacements }

    private fun endAndRestart() {
        val kept = app.runOnIdle { checkNotNull(process).registry.performSave() }
        app.runOnIdle { process = null }
        app.runOnIdle { process = Process(kept) }
    }
}
