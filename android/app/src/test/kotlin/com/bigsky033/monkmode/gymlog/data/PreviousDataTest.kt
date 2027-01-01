package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.DecodedBackup
import com.bigsky033.monkmode.gymlog.domain.asInFile
import com.bigsky033.monkmode.gymlog.domain.decodeBackup
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import com.bigsky033.monkmode.gymlog.domain.summary
import java.time.OffsetDateTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PreviousDataTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: ImportTestPhone
    private lateinit var files: PreviousDataFiles

    @BeforeTest
    fun start() {
        phone = ImportTestPhone(folder.root)
        files = PreviousDataFiles(phone.context, phone.clock)
    }

    @AfterTest
    fun close() = phone.close()

    private fun read(last: Int): Backup =
        assertIs<DecodedBackup.Complete>(decodeBackup { files.open(last) }).backup

    @Test
    fun `keeps the data of before, and says from when it is`() {
        assertNull(files.find(last = 0))
        val now = phone.log("Back squat")

        files.keep(now, phone.log("Wall sit"), Replacement.Import, next = 1)

        val time = OffsetDateTime.now(phone.clock)
        val expected = PreviousData(time, Replacement.Import, now.summary())
        assertEquals(expected, files.find(last = 1))
        assertEquals(now.asInFile(), read(last = 1).asInFile())
        // Without the notes, the data itself still knows that
        val notes = phone.previousData.resolve("1.notes")
        val text = notes.readText()
        listOf("", text.dropLast(1), text.replace("2030-05-14T19", "2030-05-14T99")).forEach {
            notes.writeText(it)
            assertEquals(expected, files.find(last = 1))
        }
        notes.delete()
        assertEquals(expected, files.find(last = 1))
    }

    /** Then nobody knows whether the user has changed something since the last import. */
    @Test
    fun `with damaged notes, the next import still works`() {
        val fromFile = phone.log("Wall sit")
        files.keep(phone.log("Back squat"), fromFile, Replacement.Import, next = 1)
        phone.previousData.resolve("1.notes").writeText("\\u12")

        assertEquals(Kept.NowInsteadOfOlder, files.planFor(fromFile, Replacement.Import, last = 1))
        files.keep(fromFile, phone.log("Elliptical"), Replacement.Import, next = 2)

        assertEquals(fromFile.asInFile(), read(last = 2).asInFile())
    }

    @Test
    fun `does not count before the database has changed`() {
        files.keep(phone.log("Back squat"), phone.log("Wall sit"), Replacement.Import, next = 1)

        assertNull(files.find(last = 0))
        assertEquals(Replacement.Import, files.deleteUnfinished(last = 0))
        assertEquals(emptyList(), phone.previousData.list()?.toList())
        assertNull(files.deleteUnfinished(last = 0))
    }

    @Test
    fun `what came from a file does not take the place of older data`() {
        val first = phone.log("Back squat")
        val fromFile = phone.log("Wall sit")
        files.keep(first, fromFile, Replacement.Import, next = 1)
        assertEquals(Kept.Older, files.planFor(fromFile, Replacement.Import, last = 1))
        assertEquals(Kept.Nothing, files.planFor(empty, Replacement.Import, last = 1))
        val changed = phone.log("Elliptical")
        assertEquals(Kept.NowInsteadOfOlder, files.planFor(changed, Replacement.Import, last = 1))
        // Or else, the older data would be in the app and in the file, and the other one nowhere
        assertEquals(Kept.NowInsteadOfOlder, files.planFor(fromFile, Replacement.Restore, last = 1))

        files.keep(fromFile, changed, Replacement.Import, next = 2)

        assertEquals(first.asInFile(), read(last = 2).asInFile())
        assertEquals(emptyList(), files.findOutdated(last = 2))
    }

    @Test
    fun `nothing takes the place of older data when its folder cannot be read`() {
        val fromFile = phone.log("Wall sit")
        files.keep(phone.log("Back squat"), fromFile, Replacement.Import, next = 1)
        phone.previousData.setReadable(false)
        try {
            assertFails { files.keep(fromFile, phone.log("Elliptical"), Replacement.Import, 2) }
            assertFails { files.find(last = 1) }
        } finally {
            phone.previousData.setReadable(true)
        }
        assertFalse(phone.previousData.resolve("2.json").exists())
    }

    @Test
    fun `newer data takes the place of older data`() {
        files.keep(phone.log("Back squat"), phone.log("Wall sit"), Replacement.Import, next = 1)
        val now = phone.log("Elliptical")

        files.keep(now, phone.log("Air squat"), Replacement.Restore, next = 2)

        assertEquals(now.asInFile(), read(last = 2).asInFile())
        val outdated = files.findOutdated(last = 2).map { it.name }.sorted()
        assertEquals(listOf("1.json", "1.notes"), outdated)
    }

    /** The first version of the app with an import had no Routines, and its notes do not mention them. */
    @Test
    fun `the notes of an older version stay readable`() {
        val now = phone.log("Back squat")
        val withRoutine = now.copy(routines = listOf(newRoutine("Bench day")))
        files.keep(withRoutine, phone.log("Wall sit"), Replacement.Restore, next = 1)
        assertEquals(1, files.find(last = 1)?.content?.routines)
        val notes = phone.previousData.resolve("1.notes")

        val text = notes.readText()
        val older = text.replace(",\"routines\":1", "")
        assertNotEquals(older, text)
        notes.writeText(older)

        // Only the notes know that it was a restore
        val time = OffsetDateTime.now(phone.clock)
        val expected = PreviousData(time, Replacement.Restore, now.summary())
        assertEquals(expected, files.find(last = 1))
    }

    @Test
    fun `a gym log with nothing but a Routine is kept`() {
        val now = empty.copy(routines = listOf(newRoutine("Bench day")))
        assertEquals(Kept.Now, files.planFor(now, Replacement.Import, last = 0))

        files.keep(now, phone.log("Wall sit"), Replacement.Import, next = 1)

        assertEquals(now, read(last = 1))
        // A Routine that the user has added since the import is a change
        val fromFile = phone.log("Wall sit")
        files.keep(now, fromFile, Replacement.Import, next = 2)
        val changed = fromFile.copy(routines = now.routines)
        assertEquals(Kept.NowInsteadOfOlder, files.planFor(changed, Replacement.Import, last = 2))
    }

    @Test
    fun `an empty gym log is not kept`() {
        assertEquals(Kept.Nothing, files.planFor(empty, Replacement.Import, last = 0))

        files.keep(empty, phone.log("Wall sit"), Replacement.Import, next = 1)

        assertNull(files.find(last = 1))
    }

    private val empty = Backup(emptyList(), emptyList(), emptyList())
}
