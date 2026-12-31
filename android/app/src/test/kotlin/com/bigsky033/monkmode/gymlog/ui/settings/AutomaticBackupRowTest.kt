package com.bigsky033.monkmode.gymlog.ui.settings

import android.content.Intent
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.AutomaticBackups
import com.bigsky033.monkmode.gymlog.data.BackupTestPhone
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class AutomaticBackupRowTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: BackupTestPhone
    private lateinit var backups: AutomaticBackups

    @BeforeTest
    fun start() {
        phone = BackupTestPhone(folder.root)
        // The row shows the time of the phone, and the clock of the test has UTC
        val evening = LocalDateTime.of(2030, 5, 14, 19, 0).atZone(ZoneId.systemDefault())
        phone.clock.time = evening.withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime()
        backups = phone.start()
        val viewModel = AutomaticBackupViewModel(backups)
        app.runOnUiThread {
            app.activity.setContent {
                val status by viewModel.status.collectAsState()
                AutomaticBackupRow(status, viewModel)
            }
        }
    }

    @AfterTest
    fun close() = phone.close()

    @Test
    @Config(qualifiers = "en")
    fun `shows the folder, the last Backup and what is wrong in English`() = assertShows(
        none = "Choose a folder, and the app saves a backup there after every workout.",
        neverSaved = "Backups\nNo backup saved yet",
        lastSaved = "Backups\nLast backup: May 14, 2030, 7:00 PM",
        lost = "Choose a folder again.",
        turnOff = "Turn off"
    )

    @Test
    @Config(qualifiers = "ko")
    fun `shows the folder, the last Backup and what is wrong in Korean`() = assertShows(
        none = "폴더를 선택해 두면 운동을 완료할 때마다 백업을 저장합니다.",
        neverSaved = "Backups\n아직 저장한 백업이 없습니다",
        lastSaved = "Backups\n마지막 백업: 2030년 5월 14일 오후 7:00",
        lost = "폴더를 다시 선택해 주세요.",
        turnOff = "끄기"
    )

    private fun assertShows(
        none: String,
        neverSaved: String,
        lastSaved: String,
        lost: String,
        turnOff: String
    ) = runBlocking {
        waitFor(none)
        app.onNodeWithText(turnOff).assertDoesNotExist()

        // Nothing is in the gym log yet
        backups.choose(phone.address).join()
        waitFor(neverSaved)

        phone.finish("Back squat")
        waitFor(lastSaved)
        app.onNode(hasText(lost, substring = true)).assertDoesNotExist()

        // It stays until it is solved, also when the user has closed the message
        phone.folder.giveAccessBack()
        phone.clock.time = phone.clock.time.plusDays(1)
        phone.finish("Wall sit")
        waitFor(lost)
        backups.clearFailure()
        waitFor(lastSaved)
        waitFor(lost)

        backups.choose(phone.address).join()
        app.waitUntilDoesNotExist(hasText(lost, substring = true), WAIT_LIMIT)

        app.onNodeWithText(turnOff).performClick()
        waitFor(none)
        app.onNodeWithText(turnOff).assertDoesNotExist()
        assertNull(shadowOf(app.activity).nextStartedActivity)
    }

    @Test
    @Config(qualifiers = "en")
    fun `two quick taps open one folder picker`() {
        waitFor("Automatic backup folder")
        repeat(2) { app.onNodeWithText("Automatic backup folder").performClick() }

        assertEquals(
            Intent.ACTION_OPEN_DOCUMENT_TREE,
            shadowOf(app.activity).nextStartedActivity.action
        )
        assertNull(shadowOf(app.activity).nextStartedActivity)
    }

    private fun waitFor(text: String) =
        app.waitUntilExactlyOneExists(hasText(text, substring = true), WAIT_LIMIT)
}
