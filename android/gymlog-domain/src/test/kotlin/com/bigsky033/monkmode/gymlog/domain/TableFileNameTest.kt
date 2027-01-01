package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

class TableFileNameTest {
    private val period = Period(LocalDate.of(2030, 5, 1), LocalDate.of(2030, 5, 12))
    private val time = LocalDateTime.of(2030, 5, 14, 19, 32)

    @Test
    fun `the name shows the period`() {
        assertEquals("gym-log-sets-all-20300514-193200.csv", tableFileName(null, time))
        assertEquals(
            "gym-log-sets-2030-05-01-to-2030-05-12-20300514-193200.csv",
            tableFileName(period, time)
        )
    }

    @Test
    fun `two exports of the same day have different names`() {
        assertNotEquals(tableFileName(period, time), tableFileName(period, time.plusMinutes(1)))
    }

    /** Otherwise the app could delete it in the folder for Automatic Backups. */
    @Test
    fun `no Automatic Backup has such a name`() {
        assertFalse(isAutomaticBackup(tableFileName(null, time)))
        assertFalse(isAutomaticBackup(tableFileName(period, time)))
    }
}
