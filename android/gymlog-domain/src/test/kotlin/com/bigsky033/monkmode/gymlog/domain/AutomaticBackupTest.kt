package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class AutomaticBackupTest {
    @Test
    fun `the name has the time`() {
        val time = LocalDateTime.of(2030, 5, 14, 19, 32, 0, 999_999_999)

        assertEquals("gym-log-auto-20300514-193200.json", automaticBackupName(time, emptyList()))
    }

    @Test
    fun `a name that is taken leads to the next free second, whatever its capitals are`() {
        val taken = listOf(
            "gym-log-auto-20301231-235959.json",
            "GYM-LOG-AUTO-20310101-000000.JSON",
            "gym-log-auto-20310101-000002.json",
            "gym-log-20310101-000001.json"
        )

        val name = automaticBackupName(LocalDateTime.of(2030, 12, 31, 23, 59, 59), taken)

        assertEquals("gym-log-auto-20310101-000001.json", name)
    }
}
