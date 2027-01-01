package com.bigsky033.monkmode.gymlog.ui.settings

import androidx.activity.compose.setContent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.ExportFiles
import com.bigsky033.monkmode.gymlog.data.ImportTestPhone
import com.bigsky033.monkmode.gymlog.data.TableMaker
import com.bigsky033.monkmode.gymlog.data.trainOn
import com.bigsky033.monkmode.gymlog.domain.Period
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.cancel
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What is in the sheet, on May 14, 2030. [ExportTableTest] opens it from Settings. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class TableExportSheetTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: ImportTestPhone
    private lateinit var viewModel: TableExportViewModel

    @BeforeTest
    fun start() {
        phone = ImportTestPhone(folder.root)
        phone.data.trainOn(listOf(may(7), may(12)))
        val imports = phone.start()
        val tables = TableMaker(phone.data, imports, phone.clock)
        viewModel =
            TableExportViewModel(SavedStateHandle(), tables, ExportFiles(phone.context), imports)
        app.runOnUiThread {
            app.activity.setContent { TableExport(viewModel, onPlaceChosen = {}) }
        }
    }

    @AfterTest
    fun close() {
        viewModel.viewModelScope.cancel()
        phone.close()
    }

    @Test
    @Config(qualifiers = "en")
    fun `chooses the first and the last date in English`() = chooseDates(
        everything = "Everything",
        dates = "Choose dates",
        firstDate = "First date, May 7, 2030",
        lastDate = "Last date, May 14, 2030",
        day = { "May $it, 2030" },
        ok = "OK",
        nothing = "No ticked sets in this period",
        buttons = listOf("Save", "Share")
    )

    @Test
    @Config(qualifiers = "ko")
    fun `chooses the first and the last date in Korean`() = chooseDates(
        everything = "전체",
        dates = "날짜 선택",
        firstDate = "시작일, 2030년 5월 7일",
        lastDate = "종료일, 2030년 5월 14일",
        day = { "2030년 5월 ${it}일" },
        ok = "확인",
        nothing = "이 기간에 완료한 세트가 없습니다",
        buttons = listOf("저장", "공유")
    )

    private fun chooseDates(
        everything: String,
        dates: String,
        firstDate: String,
        lastDate: String,
        day: (Int) -> String,
        ok: String,
        nothing: String,
        buttons: List<String>
    ) {
        waitFor(hasText(everything) and isSelected())
        tap(hasText(dates))

        // A period cannot end before it starts
        tap(hasContentDescription(lastDate))
        waitFor(isDay(day(6)))
        app.onNode(isDay(day(6))).assertIsNotEnabled()
        app.onNode(isDay(day(7))).assertIsEnabled()
        tap(isDay(day(11)))
        tap(hasText(ok))
        app.waitUntilDoesNotExist(hasText(ok), WAIT_LIMIT)
        assertEquals(Period(may(7), may(11)), viewModel.state.value.period)

        tap(hasContentDescription(firstDate))
        waitFor(isDay(day(12)))
        app.onNode(isDay(day(12))).assertIsNotEnabled()
        tap(isDay(day(8)))
        tap(hasText(ok))
        waitFor(hasText(nothing))
        assertEquals(Period(may(8), may(11)), viewModel.state.value.period)
        buttons.forEach { app.onNode(hasText(it)).assertIsNotEnabled() }

        tap(hasText(everything))
        app.waitUntilDoesNotExist(hasText(nothing), WAIT_LIMIT)
        buttons.forEach { app.onNode(hasText(it)).assertIsEnabled() }
    }

    /** The date picker says the whole date, and the day of the week is before or after it. */
    private fun isDay(date: String) = hasText(date, substring = true) and isSelectable()

    /** Right after a change, a tap can be the second one of a double tap, and does nothing. */
    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        app.mainClock.advanceTimeBy(500)
        app.onNode(matcher).also { runCatching { it.performScrollTo() } }.performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun may(day: Int) = LocalDate.of(2030, 5, day)
}
