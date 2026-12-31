package com.bigsky033.monkmode.app

import androidx.activity.compose.setContent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.gymlog.data.ImportProblem
import com.bigsky033.monkmode.gymlog.data.ImportTestPhone
import com.bigsky033.monkmode.gymlog.data.Replacement
import com.bigsky033.monkmode.gymlog.domain.BackupProblem
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ImportFailedDialogTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    @Config(qualifiers = "en")
    fun `says why in English`() {
        assertSays(
            Replacement.Import,
            listOf("Import failed", "Your data has not changed.", "OK"),
            refused(BackupProblem.Empty) to "The file is empty",
            refused(BackupProblem.NotABackup) to "not a backup of this app",
            refused(BackupProblem.NewerVersion) to "Update the app",
            refused(BackupProblem.Damaged) to "damaged or incomplete",
            refused(BackupProblem.UnknownType) to "an exercise type or a weight unit",
            refused(BackupProblem.MissingExercise) to
                "or a routine in the file uses an exercise that is not in the file",
            refused(BackupProblem.DuplicateName) to "the same name twice",
            refused(BackupProblem.MissingName) to "has no name",
            refused(BackupProblem.DuplicateDate) to "two workouts on the same date",
            refused(BackupProblem.WrongDate) to "a date or a time that does not exist",
            refused(BackupProblem.WrongValues) to "do not fit its exercise",
            refused(BackupProblem.DifferentWeights) to "has different weights",
            refused(BackupProblem.NoTargetSets) to "a target of 0 sets",
            refused(BackupProblem.NegativeNumber) to "a negative number",
            refused(BackupProblem.WrongNumber) to "too large or has too many decimal places",
            ImportProblem.NoFileDialog to "no app for choosing a file",
            ImportProblem.NotRead to "could not open the file",
            ImportProblem.LogNotRead to "could not read its current data",
            ImportProblem.TooLarge to "memory of this phone is too small",
            ImportProblem.NotKept to "could not keep a copy",
            ImportProblem.NotReplaced to "could not save the new data",
            ImportProblem.Interrupted to "The app was closed"
        )
        assertSays(
            Replacement.Restore,
            listOf("Restore failed", "Your data has not changed.", "OK"),
            refused(BackupProblem.Damaged) to "could not read the data that it has kept",
            ImportProblem.NotRead to "could not read the data that it has kept"
        )
    }

    @Test
    @Config(qualifiers = "ko")
    fun `says why in Korean`() {
        assertSays(
            Replacement.Import,
            listOf("가져오지 못했습니다", "현재 데이터는 그대로입니다.", "확인"),
            refused(BackupProblem.Empty) to "빈 파일입니다",
            refused(BackupProblem.NotABackup) to "이 앱의 백업 파일이 아닙니다",
            refused(BackupProblem.NewerVersion) to "앱을 업데이트한 뒤",
            refused(BackupProblem.Damaged) to "손상되었거나 온전하지 않습니다",
            refused(BackupProblem.UnknownType) to "앱이 모르는 기록 방식이나 무게 단위",
            refused(BackupProblem.MissingExercise) to "기록이나 루틴에 쓰인 운동이",
            refused(BackupProblem.DuplicateName) to "이름이나 별칭이 겹치는 운동",
            refused(BackupProblem.MissingName) to "이름이 비어 있는",
            refused(BackupProblem.DuplicateDate) to "날짜가 같은 기록이 두 개",
            refused(BackupProblem.WrongDate) to "잘못된 날짜나 시각",
            refused(BackupProblem.WrongValues) to "기록 방식과 맞지 않는 세트",
            refused(BackupProblem.DifferentWeights) to "동작마다 무게가 다른 세트",
            refused(BackupProblem.NoTargetSets) to "목표가 0세트인 루틴",
            refused(BackupProblem.NegativeNumber) to "0보다 작은 숫자",
            refused(BackupProblem.WrongNumber) to "소수 자릿수가 너무 많은",
            ImportProblem.NoFileDialog to "파일을 고르는 앱이 없습니다",
            ImportProblem.NotRead to "파일을 열지 못했습니다",
            ImportProblem.LogNotRead to "현재 데이터를 읽지 못했습니다",
            ImportProblem.TooLarge to "메모리가 부족합니다",
            ImportProblem.NotKept to "따로 보관하지 못했습니다",
            ImportProblem.NotReplaced to "새 데이터를 저장하지 못했습니다",
            ImportProblem.Interrupted to "앱이 종료되었습니다"
        )
        assertSays(
            Replacement.Restore,
            listOf("되돌리지 못했습니다", "현재 데이터는 그대로입니다.", "확인"),
            refused(BackupProblem.Damaged) to "보관한 데이터를 읽지 못했습니다",
            ImportProblem.NotRead to "보관한 데이터를 읽지 못했습니다"
        )
    }

    private fun refused(problem: BackupProblem) = ImportProblem.Refused(problem)

    private fun assertSays(
        replacement: Replacement,
        always: List<String>,
        vararg texts: Pair<ImportProblem, String>
    ) {
        val imports = ImportTestPhone(folder.newFolder()).start()
        val viewModel = ImportViewModel(imports)
        app.runOnUiThread { app.activity.setContent { ImportDialog(viewModel) } }
        texts.forEach { (problem, text) ->
            val message = hasText(text, substring = true)
            app.waitUntilDoesNotExist(message, WAIT_LIMIT)

            imports.report(replacement, problem)

            app.waitUntilExactlyOneExists(message, WAIT_LIMIT)
            always.forEach { app.onNodeWithText(it).assertExists() }
            // Until then, it does not react to a double tap
            app.mainClock.advanceTimeBy(1_000)
            app.onNodeWithText(always.last()).performClick()
            app.waitUntilDoesNotExist(message, WAIT_LIMIT)
            assertNull(imports.failure.value)
        }
        // Each one that a file can have
        val problems = texts.map { it.first }.filterIsInstance<ImportProblem.Refused>()
        if (replacement == Replacement.Import) {
            assertEquals(BackupProblem.entries, problems.map { it.reason })
        }
    }
}
