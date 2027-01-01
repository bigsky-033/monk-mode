package com.bigsky033.monkmode.gymlog.ui.settings

import androidx.compose.material3.ExperimentalMaterial3Api
import java.time.LocalDate
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalMaterial3Api::class)
class AllowedDatesTest {
    private val zone = TimeZone.getDefault()

    @AfterTest
    fun restore() = TimeZone.setDefault(zone)

    @Test
    fun `a limit is one of the dates that can be chosen`() {
        assertEquals(listOf(12, 13, 14), allowed(AllowedDates(from = may(12))))
        assertEquals(listOf(10, 11, 12), allowed(AllowedDates(until = may(12))))
        assertEquals(listOf(10, 11, 12, 13, 14), allowed(AllowedDates()))
    }

    @Test
    fun `a year can be chosen when one of its dates can be`() {
        val from = AllowedDates(from = may(12))
        val until = AllowedDates(until = may(12))

        assertEquals(listOf(2030, 2031), (2029..2031).filter(from::isSelectableYear))
        assertEquals(listOf(2029, 2030), (2029..2031).filter(until::isSelectableYear))
    }

    @Test
    fun `a date stays the same wherever the phone is`() {
        listOf("Pacific/Kiritimati", "Asia/Seoul", "Pacific/Pago_Pago").forEach {
            TimeZone.setDefault(TimeZone.getTimeZone(it))
            assertEquals(may(12), dateFromPicker(may(12).toPickerMillis()), it)
        }
    }

    private fun allowed(dates: AllowedDates) =
        (10..14).filter { dates.isSelectableDate(may(it).toPickerMillis()) }

    private fun may(day: Int) = LocalDate.of(2030, 5, day)
}
