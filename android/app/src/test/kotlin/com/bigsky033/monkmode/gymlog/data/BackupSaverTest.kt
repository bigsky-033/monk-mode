package com.bigsky033.monkmode.gymlog.data

import android.system.OsConstants
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import java.util.concurrent.CountDownLatch
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val NEW = "gym-log-auto-20300514-190000.json"

@RunWith(RobolectricTestRunner::class)
class BackupSaverTest {
    @get:Rule
    val root = TemporaryFolder()

    private lateinit var phone: BackupTestPhone

    @BeforeTest
    fun start() {
        phone = BackupTestPhone(root.root)
        runBlocking { phone.chooseFolder() }
    }

    @AfterTest
    fun close() = phone.close()

    @Test
    fun `the new file has the whole gym log`() = runTest {
        phone.phone.edit("백 스쿼트")

        assertEquals(phone.clock.instant(), phone.save())

        assertEquals(listOf(NEW), phone.backups())
        phone.assertHasLog(NEW)
        assertEquals(listOf(phone.addressOf(NEW)), phone.status().files)
        assertEquals(emptySet(), phone.status().unfinished)
    }

    @Test
    fun `an empty gym log is not saved`() = runTest {
        assertNull(phone.save())

        assertEquals(emptyList(), phone.backups())
    }

    @Test
    fun `a gym log with nothing but a Routine is saved`() = runTest {
        phone.phone.routines.add(newRoutine("스쿼트 데이")).getOrThrow()

        assertNotNull(phone.save())

        phone.assertHasLog(NEW)
    }

    @Test
    fun `it has a change to a Routine that could not be saved in the app`() = runTest {
        phone.phone.edit("백 스쿼트")
        val squat = phone.phone.content().exercises.single()
        val routine = newRoutine("스쿼트 데이")
        phone.phone.routines.add(routine).getOrThrow()
        phone.phone.routines.setUnsaved(routine.add(squat))

        phone.save()

        assertEquals(squat.id, phone.phone.content().routines.single().entries.single().exerciseId)
        phone.assertHasLog(NEW)
    }

    @Test
    fun `the second one in the same second gets a name of its own`() = runTest {
        phone.phone.edit("Back squat")
        repeat(2) { phone.save() }

        assertEquals(listOf(NEW, "gym-log-auto-20300514-190001.json"), phone.backups())
    }

    @Test
    fun `a file that is not complete goes away, and all others stay`() = runTest {
        phone.phone.edit("Back squat")
        val before = phone.addBackups(12)
        val known = phone.status()
        val documents = phone.documents
        val troubles = mapOf<String, (Boolean) -> Unit>(
            "refuses" to { documents.isReadOnly = it },
            "is full" to { documents.isFull = it },
            "ends in the middle" to { documents.failsAfter = if (it) 100 else null },
            "says it at the end" to { documents.failsOnClose = it },
            "cannot be read back" to { documents.isForgetful = it }
        )
        troubles.forEach { (name, hasTrouble) ->
            hasTrouble(true)
            assertFails(name) { phone.save() }
            hasTrouble(false)

            assertEquals(before, phone.backups(), name)
            assertEquals(known, phone.status(), name)
        }
    }

    @Test
    @Config(shadows = [SlowDisk::class])
    fun `a disk that finds out later that it is full has not saved it`() = runTest {
        phone.phone.edit("Back squat")
        val before = phone.addBackups(12)
        SlowDisk.failWith(OsConstants.ENOSPC)

        assertFails { phone.save() }

        assertEquals(before, phone.backups())
    }

    @Test
    fun `the app knows of a file that it could not remove`() = runTest {
        phone.phone.edit("Back squat")
        phone.documents.failsAfter = 100
        phone.documents.canDelete = false

        assertFails { phone.save() }

        assertEquals(listOf(phone.addressOf(NEW)), phone.status().files)
        assertEquals(setOf(phone.addressOf(NEW)), phone.status().unfinished)
    }

    @Test
    fun `the app knows its file also when it had no space to store its address at first`() =
        runTest {
            phone.phone.edit("Back squat")
            val storage = FullStorage(phone.settingsFile)
            val settings = SettingsStore(storage, phone.phone.writes)
            val saver = BackupSaver(phone.phone.data, settings, phone.clock)
            phone.documents.onRead = { storage.isFull = false }

            assertNotNull(saver.saveTo(phone.folder))

            assertEquals(listOf(phone.addressOf(NEW)), phone.status().files)
            assertEquals(emptySet(), phone.status().unfinished)
        }

    @Test
    fun `its file does not belong to a folder that was chosen meanwhile`() = runTest {
        phone.phone.edit("Back squat")
        val other = ChosenFolder("${phone.documents.createFolder("Other")}", "Other")
        phone.documents.onRead = {
            runBlocking { phone.settings.saveBackupFolder(other).getOrThrow() }
        }

        assertNotNull(phone.save())

        assertEquals(BackupStatus(other), phone.status())
    }

    @Test
    fun `a folder that the app does not get to is lost`() = runTest {
        phone.phone.edit("Back squat")
        phone.folder.giveAccessBack()
        assertFailsWith<FolderLostException> { phone.save() }

        phone.folder.keepAccess()
        phone.documents.beforeEachCall = { throw IllegalStateException("Nobody expects this") }
        assertFailsWith<FolderLostException> { phone.save() }

        phone.documents.beforeEachCall = {}
        phone.documents.file("Backups").deleteRecursively()
        assertFailsWith<FolderLostException> { phone.save() }
    }

    @Test
    fun `nothing new stays when nobody waits any more and the folder answers after all`() =
        runTest {
            phone.phone.edit("Back squat")
            val before = phone.addBackups(12)
            val isAsked = CountDownLatch(1)
            val mayAnswer = CountDownLatch(1)
            phone.documents.onRead = {
                isAsked.countDown()
                mayAnswer.await()
            }
            val save = async(Dispatchers.IO) { runCatching { phone.save() } }
            isAsked.await()

            save.cancel()
            mayAnswer.countDown()
            save.join()

            assertEquals(before, phone.backups())
        }

    @Test
    fun `no file is created when the gym log cannot be read`() = runTest {
        phone.phone.edit("Back squat")
        phone.close()

        assertFails { phone.save() }

        assertEquals(emptyList(), phone.backups())
    }

    private suspend fun BackupTestPhone.save() = saver.saveTo(folder)
}
