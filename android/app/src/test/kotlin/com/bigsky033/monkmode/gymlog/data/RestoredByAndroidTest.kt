package com.bigsky033.monkmode.gymlog.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** On a new phone, Android's own backup brings back the database, but not the Previous Data. */
@RunWith(RobolectricTestRunner::class)
class RestoredByAndroidTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** What Android copies of the database. */
    private val files = listOf("gym-log.db", "gym-log.db-wal")

    @Test
    fun `starts with the whole gym log, and the next import keeps it`() = runTest {
        val (first, second) = List(2) { folder.newFolder() }
        val before = ImportTestPhone(first).use { old ->
            old.start().import(old.file(old.log("Wall sit")))
            old.start().import(old.file(old.log("Elliptical")))
            old.edit("Back squat")
            // Before the app closes the database, because Android copies without asking the app
            files.forEach { first.resolve(it).copyTo(second.resolve(it)) }
            old.previousData.deleteRecursively()
            old.content()
        }

        ImportTestPhone(second).use { new ->
            val imports = new.start().also { it.end() }

            assertEquals(before, new.content())
            assertNull(imports.previousData.value)
            assertNull(imports.failure.value)

            assertEquals(Kept.Now, imports.import(new.file(new.log("Air squat"))))
            assertEquals(Kept.NowInsteadOfOlder, new.start().restore())
            assertEquals(before, new.content())
        }
    }
}
