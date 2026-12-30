package com.bigsky033.monkmode.gymlog.data

import android.system.OsConstants
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.BackupProblem
import com.bigsky033.monkmode.gymlog.domain.encodeBackup
import java.io.FileOutputStream
import java.io.InputStream
import java.time.OffsetDateTime
import java.util.concurrent.CountDownLatch
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Before each test, there was an import already. So there is Previous Data, and after the failure, both have to be the same
 * as before.
 */
@RunWith(RobolectricTestRunner::class)
class ImportFailureTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: ImportTestPhone
    private lateinit var imports: BackupImports
    private lateinit var before: Backup
    private lateinit var previousFiles: Map<String, String>

    @BeforeTest
    fun start() = runBlocking {
        SlowDisk.onStore = {}
        phone = ImportTestPhone(folder.root)
        imports = phone.start()
        phone.edit("Back squat")
        imports.import(phone.file(phone.log("Wall sit")))
        imports.clearDone()
        phone.edit("Elliptical")
        before = phone.content()
        previousFiles = previousFiles()
    }

    @AfterTest
    fun close() = phone.close()

    private fun previousFiles() =
        phone.previousData.listFiles().orEmpty().associate { it.name to it.readText() }

    private suspend fun assertFails(
        problem: ImportProblem,
        replacement: Replacement = Replacement.Import
    ) {
        val failure = assertNotNull(imports.failure.first { it != null })
        assertEquals(problem to replacement, failure.problem to failure.replacement)
        imports.end()
        assertEquals(before, phone.content())
        assertEquals(previousFiles, previousFiles())
        assertEquals(Replacement.Import, imports.previousData.value?.replacement)
        assertEquals(1, imports.replacements.value)
        assertNull(imports.done.value)
        // It is not told twice, and the next one works
        assertNull(phone.writes.failure.value)
        imports.clear(failure)
        assertNull(imports.failure.value)
        SlowDisk.onStore = {}
        imports.import(phone.file(phone.log("Air squat")))
        assertEquals("Air squat", phone.content().exercises.single().name)
    }

    @Test
    fun `the file is gone`() = runTest {
        val file = phone.file("")
        phone.documents.file(file.lastPathSegment!!).delete()

        imports.read(file)

        assertFails(ImportProblem.NotRead)
    }

    @Test
    fun `the file is no Backup`() = runTest {
        imports.read(phone.file("Back squat 62.5 x 4"))

        assertFails(ImportProblem.Refused(BackupProblem.NotABackup))
    }

    @Test
    fun `the file never ends`() = runTest {
        imports.read(phone.file(stream = { EndlessStream { } }))

        assertFails(ImportProblem.TooLarge)
    }

    @Test
    fun `the phone has no memory left`() = runTest {
        val file = phone.file(stream = { EndlessStream { throw OutOfMemoryError() } })

        imports.read(file)

        assertFails(ImportProblem.TooLarge)
    }

    @Test
    fun `the user does not wait for a slow file`() = runTest {
        val mayGoOn = CountDownLatch(1)
        imports.read(phone.file(stream = { EndlessStream { mayGoOn.await() } }))

        imports.cancel(assertNotNull(imports.step.value))
        // The next one does not wait for it either
        imports.import(phone.file(phone.log("Air squat")))
        mayGoOn.countDown()

        assertEquals("Air squat", phone.content().exercises.single().name)
        assertNull(imports.failure.value)
    }

    @Test
    fun `there is no place for the Previous Data`() = runTest {
        val hidden = phone.previousData.resolveSibling("hidden")
        imports.read(phone.file(phone.log("Air squat")))
        val question = imports.question()
        phone.previousData.renameTo(hidden)
        phone.previousData.writeText("This is no folder")

        imports.replace(question)
        imports.end()

        phone.previousData.delete()
        hidden.renameTo(phone.previousData)
        assertFails(ImportProblem.NotKept)
    }

    /** Only when the phone really stores a file, it notices that there is no space for it. */
    @Test
    @Config(shadows = [SlowDisk::class])
    fun `the phone does not store the Previous Data`() = runTest {
        SlowDisk.failWith(OsConstants.ENOSPC)

        assertNotKept()
    }

    @Test
    @Config(shadows = [SlowDisk::class])
    fun `the Previous Data is damaged when it is read again`() = runTest {
        SlowDisk.onStore = { FileOutputStream(it).channel.truncate(100) }

        assertNotKept()
    }

    private suspend fun assertNotKept() {
        imports.read(phone.file(phone.log("Air squat")))
        imports.replace(imports.question())

        assertFails(ImportProblem.NotKept)
    }

    /** No text in the database can have half of a letter. */
    @Test
    fun `the database does not take the new data`() = runTest {
        val text = encodeBackup(phone.log("Air squat"), OffsetDateTime.now(phone.clock))
            .replace("\"fixedNote\": \"\"", "\"fixedNote\": \"\\ud83d\"")
        imports.read(phone.file(text))
        imports.replace(imports.question())

        assertFails(ImportProblem.NotReplaced)
    }

    @Test
    fun `the Previous Data is damaged when the user wants it back`() = runTest {
        val file = phone.previousData.resolve("1.json")
        file.writeText(file.readText().dropLast(20))
        previousFiles = previousFiles()

        imports.readPreviousData()

        assertFails(ImportProblem.Refused(BackupProblem.Damaged), Replacement.Restore)
    }

    @Test
    fun `the phone has no file dialog`() = runTest {
        imports.report(Replacement.Import, ImportProblem.NoFileDialog)

        assertFails(ImportProblem.NoFileDialog)
    }

    private fun ImportTestPhone.file(stream: () -> InputStream) = file("").also {
        shadowOf(context.contentResolver).registerInputStreamSupplier(it, stream)
    }

    /** Has only spaces, which could still become a Backup. */
    private class EndlessStream(private val beforeEach: () -> Unit) : InputStream() {
        override fun read() = ' '.code

        override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
            beforeEach()
            bytes.fill(' '.code.toByte(), offset, offset + length)
            return length
        }
    }
}
