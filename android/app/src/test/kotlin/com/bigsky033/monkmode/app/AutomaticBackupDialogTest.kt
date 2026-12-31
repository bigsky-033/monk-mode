package com.bigsky033.monkmode.app

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.view.MotionEvent
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.AutomaticBackups
import com.bigsky033.monkmode.gymlog.data.BackupTestPhone
import com.bigsky033.monkmode.gymlog.data.BackupTrouble
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.settings.AutomaticBackupViewModel
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class AutomaticBackupDialogTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: BackupTestPhone
    private lateinit var backups: AutomaticBackups

    @BeforeTest
    fun start() {
        phone = BackupTestPhone(folder.root)
        backups = phone.start()
        val viewModel = AutomaticBackupViewModel(backups)
        app.runOnUiThread { app.activity.setContent { AutomaticBackupDialog(viewModel) } }
    }

    @AfterTest
    fun close() = phone.close()

    @Test
    @Config(qualifiers = "en")
    fun `offers a folder and says what is wrong in English`() = assertSays(
        offer = listOf("Back up automatically?", "keeps the latest 10", "inside “Documents”"),
        notNow = "Not now",
        ok = "OK",
        BackupTrouble.FolderLost to "Choose a folder again",
        BackupTrouble.NotSaved to "enough free space, or choose another folder",
        BackupTrouble.NoFolderPicker to "no app for choosing a folder"
    )

    @Test
    @Config(qualifiers = "ko")
    fun `offers a folder and says what is wrong in Korean`() = assertSays(
        offer = listOf("자동으로 백업할까요?", "최근 10개를 보관", "‘Documents’ 폴더 안에"),
        notNow = "나중에",
        ok = "확인",
        BackupTrouble.FolderLost to "폴더를 다시 선택해 주세요",
        BackupTrouble.NotSaved to "저장 공간이 충분한지",
        BackupTrouble.NoFolderPicker to "폴더를 고르는 앱이 없습니다"
    )

    private fun assertSays(
        offer: List<String>,
        notNow: String,
        ok: String,
        vararg troubles: Pair<BackupTrouble, String>
    ) {
        phone.finished.add()
        offer.forEach { waitFor(it) }
        tap(notNow)
        waitUntilGone(offer.first())

        troubles.forEach { (trouble, text) ->
            backups.report(trouble)
            waitFor(text)
            tap(ok)
            waitUntilGone(text)
            assertNull(backups.failure.value)
        }
    }

    @Test
    fun `the question leads to the folder picker, which opens at a good place`() {
        phone.finished.add()
        waitFor(text(R.string.backup_offer))

        tap(text(R.string.backup_choose_folder))

        waitUntilGone(text(R.string.backup_offer))
        val picker = shadowOf(app.activity).nextStartedActivity
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, picker.action)
        val place = picker.getParcelableExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri::class.java)
        assertEquals("primary:Documents", DocumentsContract.getDocumentId(place))
        assertFalse(backups.isOffering.value)
    }

    @Test
    fun `so does the message, but not when there is no picker`() {
        shadowOf(app.activity.application).checkActivities(true)
        backups.report(BackupTrouble.FolderLost)
        waitFor(text(R.string.backup_folder_lost))

        tap(text(R.string.backup_choose_folder))

        waitFor(text(R.string.backup_no_folder_picker))
        app.onNodeWithText(text(R.string.backup_choose_folder)).assertDoesNotExist()
    }

    @Test
    fun `the second tap of a double tap on Finish does not answer the question`() {
        app.mainClock.autoAdvance = false
        phone.finished.add()
        app.waitUntil(WAIT_LIMIT) { backups.isOffering.value }
        app.waitUntil(WAIT_LIMIT) {
            app.mainClock.advanceTimeByFrame()
            app.onAllNodes(hasText(text(R.string.backup_offer))).fetchSemanticsNodes().isNotEmpty()
        }

        listOf(R.string.backup_not_now, R.string.backup_choose_folder).forEach {
            app.onNodeWithText(text(it)).performClick()
            app.mainClock.advanceTimeByFrame()
            assertTrue(backups.isOffering.value)
        }

        app.mainClock.advanceTimeBy(1_000)
        app.onNodeWithText(text(R.string.backup_not_now)).performClick()
        assertFalse(backups.isOffering.value)
    }

    @Test
    fun `a tap next to the question does not answer it`() {
        phone.finished.add()
        waitFor(text(R.string.backup_offer))

        val window = ShadowDialog.getLatestDialog()
        app.runOnUiThread {
            listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach {
                window.onTouchEvent(MotionEvent.obtain(0, 0, it, -10f, -10f, 0))
            }
        }

        app.waitForIdle()
        assertTrue(backups.isOffering.value)
    }

    private fun tap(text: String) {
        app.mainClock.advanceTimeBy(1_000)
        app.onNodeWithText(text).performClick()
    }

    private fun waitFor(text: String) =
        app.waitUntilExactlyOneExists(hasText(text, substring = true), WAIT_LIMIT)

    private fun waitUntilGone(text: String) =
        app.waitUntilDoesNotExist(hasText(text, substring = true), WAIT_LIMIT)

    private fun text(@StringRes id: Int) = app.activity.getString(id)
}
