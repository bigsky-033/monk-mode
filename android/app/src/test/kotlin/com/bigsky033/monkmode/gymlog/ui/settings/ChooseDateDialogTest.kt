package com.bigsky033.monkmode.gymlog.ui.settings

import android.icu.util.Calendar
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.bigsky033.monkmode.app.MainActivity
import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The newest Android and the oldest one each format dates in their own way. */
@Config(sdk = [29, 37])
@RunWith(RobolectricTestRunner::class)
class ChooseDateDialogTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    @Config(qualifiers = "en-rUS")
    fun `the week starts on Monday in English`() = assertStartsOnMonday(
        weekdays = listOf(
            "Monday",
            "Tuesday",
            "Wednesday",
            "Thursday",
            "Friday",
            "Saturday",
            "Sunday"
        ),
        selected = "May 7, 2030",
        month = "May 2030",
        day = { date, weekday -> "$weekday, May $date, 2030" }
    )

    @Test
    @Config(qualifiers = "ko-rKR")
    fun `the week starts on Monday in Korean`() = assertStartsOnMonday(
        weekdays = listOf("월요일", "화요일", "수요일", "목요일", "금요일", "토요일", "일요일"),
        selected = "2030년 5월 7일",
        month = "2030년 5월",
        day = { date, weekday -> "2030년 5월 ${date}일 $weekday" }
    )

    /**
     * The tests above run with the `java.time` of the computer, which knows more than the one of Android 10. That one
     * asks this calendar of Android for the first day of the week.
     */
    @Test
    fun `Android 10 knows the first day, too`() {
        listOf("en-US", "en", "ko-KR", "ko", "en-US-u-fw-sun").map(Locale::forLanguageTag).forEach {
            val firstDay = Calendar.getInstance(it.withWeekFromMonday()).firstDayOfWeek
            assertEquals(Calendar.MONDAY, firstDay, "$it")
        }
    }

    private fun assertStartsOnMonday(
        weekdays: List<String>,
        selected: String,
        month: String,
        day: (date: Int, weekday: String) -> String
    ) {
        app.runOnUiThread {
            app.activity.setContent {
                ChooseDateDialog("", LocalDate.of(2030, 5, 7), AllowedDates(), {}, {})
            }
        }

        val columns = weekdays.map {
            app.onNode(hasContentDescription(it)).fetchSemanticsNode().middle
        }
        assertEquals(columns.sorted(), columns)
        // May 1, 2030 is a Wednesday
        (1..31).forEach { date ->
            val weekday = (date + 1) % 7
            val text = day(date, weekdays[weekday])
            val node = app.onNode(hasText(text) and isSelectable()).fetchSemanticsNode()
            assertEquals(columns[weekday], node.middle, text)
        }
        app.onNode(hasText(selected)).assertExists()
        app.onNode(hasText(month)).assertExists()
    }

    /** Also when it has to be scrolled into sight. */
    private val SemanticsNode.middle get() = positionInRoot.x + size.width / 2f
}
