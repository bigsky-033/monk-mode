package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.BackupSummary
import com.bigsky033.monkmode.gymlog.domain.asInFile
import com.bigsky033.monkmode.gymlog.domain.summary
import java.time.OffsetDateTime
import java.util.concurrent.CountDownLatch
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class BackupImportsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: ImportTestPhone
    private lateinit var imports: BackupImports

    @BeforeTest
    fun start() {
        phone = ImportTestPhone(folder.root)
        imports = phone.start()
    }

    @AfterTest
    fun close() = phone.close()

    @Test
    fun `asks before anything changes`() = runTest {
        phone.edit("Back squat")
        val before = phone.content()
        val new = phone.log("Wall sit")
        val file = phone.file(new)
        phone.clock.time = phone.clock.time.plusDays(1)

        imports.read(file)
        val question = imports.question()

        assertEquals(Replacement.Import, question.replacement)
        assertEquals(new.summary(), question.new)
        assertEquals(
            BackupSummary(exercises = 1, routines = 0, workouts = 0, dates = null),
            question.now
        )
        assertEquals(OffsetDateTime.parse("2030-05-14T19:00:00Z"), question.madeAt)
        assertEquals(before, phone.content())
        assertNull(imports.previousData.value)
    }

    @Test
    fun `after a yes, everything is as in the file`() = runTest {
        phone.edit("Back squat")
        val new = phone.log("Wall sit")

        assertEquals(Kept.Now, imports.import(phone.file(new)))

        assertEquals(new.asInFile(), phone.content())
        assertEquals(Replacement.Import, imports.done.value)
        assertEquals(1, imports.replacements.value)
        assertNull(imports.failure.value)
    }

    @Test
    fun `the Previous Data brings back what was there, also after a restart`() = runTest {
        phone.edit("Back squat")
        val before = phone.content()
        val new = phone.log("Wall sit")
        imports.import(phone.file(new))

        val restarted = phone.start()
        val expected =
            PreviousData(OffsetDateTime.now(phone.clock), Replacement.Import, before.summary())
        assertEquals(expected, restarted.previousData.first { it != null })
        phone.clock.time = phone.clock.time.plusDays(1)
        assertEquals(Kept.NowInsteadOfOlder, restarted.restore())

        assertEquals(before, phone.content())
        assertEquals(Replacement.Restore, restarted.done.value)
        // And back again
        val swapped =
            PreviousData(OffsetDateTime.now(phone.clock), Replacement.Restore, new.summary())
        assertEquals(swapped, restarted.previousData.value)
        restarted.restore()
        assertEquals(new.asInFile(), phone.content())
    }

    @Test
    fun `the user can say no`() = runTest {
        phone.edit("Back squat")
        val before = phone.content()
        imports.read(phone.file(phone.log("Wall sit")))
        val question = imports.question()

        imports.cancel(question)
        // The other half of a double tap
        imports.replace(question)

        assertNull(imports.step.value)
        assertEquals(before, phone.content())
        assertNull(imports.failure.value)
    }

    @Test
    fun `only one import goes on at a time`() = runTest {
        val wallSit = phone.file(phone.log("Wall sit"))
        val elliptical = phone.file(phone.log("Elliptical"))

        imports.read(wallSit)
        val reading = imports.step.value
        imports.read(elliptical)
        assertSame(reading, imports.step.value)
        val question = imports.question()
        imports.readPreviousData()
        assertSame(question, imports.step.value)
        imports.replace(question)
        assertIs<ImportStep.Replacing>(imports.step.value)
        imports.replace(question)
        imports.end()

        assertEquals("Wall sit", phone.content().exercises.single().name)
        assertEquals(1, imports.replacements.value)
    }

    /** The dialog would close, and what the user does then would belong to data that is gone in a moment. */
    @Test
    @Config(shadows = [SlowDisk::class])
    fun `nobody can cancel while the data is being replaced`() = runTest {
        val mayGoOn = CountDownLatch(1)
        SlowDisk.onStore = { mayGoOn.await() }
        phone.edit("Back squat")
        imports.read(phone.file(phone.log("Wall sit")))
        imports.replace(imports.question())
        val replacing = assertIs<ImportStep.Replacing>(imports.step.value)

        imports.cancel(replacing)

        assertSame(replacing, imports.step.value)
        SlowDisk.onStore = {}
        mayGoOn.countDown()
        imports.end()
        assertEquals("Wall sit", phone.content().exercises.single().name)
    }

    @Test
    fun `the user hears once that it has worked`() = runTest {
        val file = phone.file(phone.log("Wall sit"))
        imports.import(file)
        assertEquals(Replacement.Import, imports.done.value)

        imports.clearDone()
        assertNull(imports.done.value)

        imports.import(file)
        imports.read(file)
        // It is about the one from before
        assertNull(imports.done.value)
    }
}
