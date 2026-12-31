package com.bigsky033.monkmode.gymlog.ui

import com.bigsky033.monkmode.app.MonkModeApplication
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.robolectric.RuntimeEnvironment

/**
 * As if the app had already offered to back up automatically. Otherwise it does so after the first Finish, in front of what
 * the test looks at.
 */
fun answerBackupOffer() {
    val app = RuntimeEnvironment.getApplication() as MonkModeApplication
    assertTrue(runBlocking { app.settings.offerBackupFolder() })
}
