package com.bigsky033.monkmode.gymlog.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.bigsky033.monkmode.gymlog.domain.asInFile
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Android can end the app at any time, and the phone can go off. Each new [BackupImports] is the next start of the app. */
@RunWith(RobolectricTestRunner::class)
class InterruptedImportTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: ImportTestPhone

    @BeforeTest
    fun start() {
        phone = ImportTestPhone(folder.root)
    }

    @AfterTest
    fun close() = phone.close()

    private val fileNames get() = phone.previousData.list().orEmpty().sorted()

    /** Everything up to the moment before the database changes. Then the app is gone. */
    private suspend fun keepOnly(replacement: Replacement) {
        val number = phone.data.replacements() + 1
        PreviousDataFiles(phone.context, phone.clock)
            .keep(phone.data.readAll(), phone.log("Air squat"), replacement, number)
    }

    @Test
    fun `ended before the database has changed, nothing has happened`() = runTest {
        phone.edit("Back squat")
        val first = phone.content()
        phone.start().import(phone.file(phone.log("Wall sit")))
        phone.edit("Elliptical")
        val before = phone.content()
        keepOnly(Replacement.Restore)
        assertEquals(listOf("1.json", "1.notes", "2.json", "2.notes"), fileNames)

        val imports = phone.start()

        val failure = assertNotNull(imports.failure.first { it != null })
        assertEquals(ImportProblem.Interrupted, failure.problem)
        assertEquals(Replacement.Restore, failure.replacement)
        imports.end()
        assertEquals(before, phone.content())
        assertEquals(listOf("1.json", "1.notes"), fileNames)
        imports.restore()
        assertEquals(first, phone.content())
        assertNothingToSay()
    }

    /** The first thing that is there is a file that is not complete, or even empty. */
    @Test
    fun `ended while the first file was written`() = runTest {
        phone.edit("Back squat")
        phone.previousData.mkdirs()
        phone.previousData.resolve("1.notes").writeText("")

        val imports = phone.start()

        assertEquals(ImportProblem.Interrupted, imports.failure.first { it != null }?.problem)
        imports.end()
        assertNull(imports.previousData.value)
        assertEquals(emptyList(), fileNames)
        assertNothingToSay()
    }

    @Test
    fun `ended right after the database has changed, the import has happened`() = runTest {
        phone.edit("Back squat")
        phone.start().import(phone.file(phone.log("Wall sit")))
        phone.edit("Elliptical")
        val before = phone.content()
        val new = phone.log("Air squat")
        val files = PreviousDataFiles(phone.context, phone.clock)
        phone.data.replaceAll(new) { now, number ->
            files.keep(now, new, Replacement.Import, number)
        }
        assertEquals(listOf("1.json", "1.notes", "2.json", "2.notes"), fileNames)

        val imports = phone.start()

        imports.previousData.first { it != null }
        assertNull(imports.failure.value)
        assertEquals(2, imports.replacements.value)
        assertEquals(new.asInFile(), phone.content())
        imports.restore()
        assertEquals(before, phone.content())
        assertEquals(listOf("3.json", "3.notes"), fileNames)
    }

    /** Until then, the phone could go off and still have the old gym log. That needs the older Previous Data. */
    @Test
    fun `the older data stays until the phone has stored the new gym log`() = runTest {
        phone.edit("Back squat")
        phone.start().import(phone.file(phone.log("Wall sit")))
        phone.edit("Elliptical")
        // As long as somebody reads, SQLite cannot put everything into its file
        val reader = BundledSQLiteDriver().open(folder.root.resolve("gym-log.db").path)
        reader.execSQL("BEGIN")
        reader.prepare("SELECT COUNT(*) FROM exercise").use { it.step() }

        phone.start().import(phone.file(phone.log("Air squat")))

        assertEquals(listOf("1.json", "1.notes", "2.json", "2.notes"), fileNames)
        reader.close()
        phone.start()
        withContext(Dispatchers.Default) {
            withTimeout(WAIT_LIMIT) {
                while (fileNames != listOf("2.json", "2.notes")) delay(10)
            }
        }
    }

    private suspend fun assertNothingToSay() {
        val imports = phone.start()
        imports.end()
        assertNull(imports.failure.value)
    }
}
