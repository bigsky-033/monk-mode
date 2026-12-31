package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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

    @Test
    fun `the eleventh one makes only the oldest outdated`() {
        assertEquals(emptyList(), outdatedBackups(emptyList<Int>()))
        assertEquals(emptyList(), outdatedBackups((1..10).toList()))
        assertEquals(listOf(1), outdatedBackups((1..11).toList()))
        assertEquals((1..5).toList(), outdatedBackups((1..15).toList()))
    }

    @Test
    fun `no other name counts`() {
        val others = listOf(
            "gym-log-20300501-193200.json",
            "gym-log-auto-20300501-193200.json (1)",
            "gym-log-auto-20300501-193200 (1).json",
            "gym-log-auto-20300501-193200.json.bak",
            "gym-log-auto-20300501-193200.json\n",
            " gym-log-auto-20300501-193200.json",
            "my gym-log-auto-20300501-193200.json",
            "GYM-LOG-AUTO-20300501-193200.JSON",
            "gym-log-auto-20300501-193200xjson",
            "gym-log-auto-2030051-193200.json",
            "gym-log-auto-20300501-1932000.json",
            "gym-log-auto-20300501.json",
            "gym-log-auto-٢٠٣٠٠٥٠١-١٩٣٢٠٠.json",
            "gym-log-sets-20300501-193200.csv",
            ""
        )
        assertEquals(emptyList(), others.filter(::isAutomaticBackup))
        assertTrue(isAutomaticBackup("gym-log-auto-20300501-193200.json"))
    }
}
