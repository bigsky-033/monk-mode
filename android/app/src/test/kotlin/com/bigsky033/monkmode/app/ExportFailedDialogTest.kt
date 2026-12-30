package com.bigsky033.monkmode.app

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
import com.bigsky033.monkmode.gymlog.data.ExportFailure
import com.bigsky033.monkmode.gymlog.data.ExportFiles
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ExportFailedDialogTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    @Config(qualifiers = "en")
    fun `says what has become of the file in English`() = assertSays(
        close = "OK",
        ExportFailure.NotMade to "Wait a moment",
        ExportFailure.EmptyFileLeft to "an empty file is left",
        ExportFailure.NoFileDialog to "Share the file instead",
        ExportFailure.NotSaved to "enough free space, or choose another place",
        ExportFailure.ReplacedFileLost to "the file that you replaced is lost. Save again",
        ExportFailure.BrokenFileLeft to "First save again in another place, then delete",
        ExportFailure.Interrupted to "The app was closed while it was saving",
        ExportFailure.NotShared to "could not be created"
    )

    @Test
    @Config(qualifiers = "ko")
    fun `says what has become of the file in Korean`() = assertSays(
        close = "확인",
        ExportFailure.NotMade to "잠시 후 다시",
        ExportFailure.EmptyFileLeft to "빈 파일이 남아 있습니다",
        ExportFailure.NoFileDialog to "대신 파일을 공유해",
        ExportFailure.NotSaved to "다른 위치를 선택해",
        ExportFailure.ReplacedFileLost to "기존 파일은 사라졌습니다. 다른 위치에 다시",
        ExportFailure.BrokenFileLeft to "먼저 다른 위치에 다시 저장한 다음",
        ExportFailure.Interrupted to "저장하는 도중에 앱이 종료되어",
        ExportFailure.NotShared to "만들지 못했습니다."
    )

    @Test
    fun `a tap next to it does not close it unread`() {
        val files = showDialog()
        files.report(ExportFailure.NotSaved)
        app.waitUntilExactlyOneExists(hasText(text(R.string.export_not_saved)), WAIT_LIMIT)

        val window = ShadowDialog.getLatestDialog()
        app.runOnUiThread {
            listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach {
                window.onTouchEvent(MotionEvent.obtain(0, 0, it, -10f, -10f, 0))
            }
        }

        app.waitForIdle()
        assertEquals(ExportFailure.NotSaved, files.failure.value)
    }

    private fun assertSays(close: String, vararg texts: Pair<ExportFailure, String>) {
        val files = showDialog()
        texts.forEach { (failure, text) ->
            val message = hasText(text, substring = true)
            app.waitUntilDoesNotExist(message, WAIT_LIMIT)

            files.report(failure)
            app.waitUntilExactlyOneExists(message, WAIT_LIMIT)

            app.onNodeWithText(close).performClick()
            app.waitUntilDoesNotExist(message, WAIT_LIMIT)
            assertNull(files.failure.value)
        }
    }
    private fun showDialog(): ExportFiles {
        val files = ExportFiles(app.activity)
        val viewModel = ExportFailedViewModel(files)
        app.runOnUiThread { app.activity.setContent { ExportFailedDialog(viewModel) } }
        return files
    }

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
