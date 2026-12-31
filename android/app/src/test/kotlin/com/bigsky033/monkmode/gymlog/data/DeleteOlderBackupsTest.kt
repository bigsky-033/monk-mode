package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.automaticBackupName
import com.bigsky033.monkmode.gymlog.domain.encodeBackup
import java.io.IOException
import java.time.OffsetDateTime
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val NEW = "gym-log-auto-20300514-190000.json"
private const val NEXT_DAY = "gym-log-auto-20300515-190000.json"

/** What is left of a Backup when the app ends in the middle. */
private const val LEFT = "gym-log-auto-20300513-080000.json"

/** The folder belongs to the user. [BackupTestPhone.backups] also checks that everything else in it is as before. */
@RunWith(RobolectricTestRunner::class)
class DeleteOlderBackupsTest {
    @get:Rule
    val root = TemporaryFolder()

    private lateinit var phone: BackupTestPhone

    @BeforeTest
    fun start() {
        phone = BackupTestPhone(root.root)
        runBlocking {
            phone.chooseFolder()
            phone.phone.edit("Back squat")
        }
    }

    @AfterTest
    fun close() = phone.close()

    @Test
    fun `the tenth one deletes nothing, and the eleventh only the oldest`() = runTest {
        val before = phone.addBackups(9)

        phone.save()
        assertEquals(before + NEW, phone.backups())

        nextDay()
        phone.save()
        assertEquals(before.drop(1) + NEW + NEXT_DAY, phone.backups())
        assertEquals(phone.backups().map(phone::addressOf), phone.status().files)
    }

    @Test
    fun `all files are ten in the end, even when there were more`() = runTest {
        val before = phone.addBackups(13)

        phone.save()

        assertEquals(before.takeLast(9) + NEW, phone.backups())
    }

    @Test
    fun `Backups that the app has not saved itself stay, whatever their time is`() = runTest {
        val foreign =
            phone.addForeignBackups(10, month = 4) + phone.addForeignBackups(10, month = 6)

        val own = List(11) {
            nextDay()
            phone.save()
            automaticBackupName(phone.clock.time, emptyList())
        }

        assertEquals((foreign + own.drop(1)).sorted(), phone.backups())
    }

    @Test
    fun `the last ones that were saved stay, also when the clock is set back`() = runTest {
        val ahead = phone.addBackups(10, month = 12)

        val names = List(4) {
            nextDay()
            phone.save()
            automaticBackupName(phone.clock.time, emptyList())
        }

        assertEquals(names + ahead.drop(4), phone.backups())
    }

    @Test
    fun `a file that is listed twice is only one`() = runTest {
        val ahead = phone.addBackups(10, month = 12)
        phone.documents.listsTwice = true

        phone.save()

        assertEquals(listOf(NEW) + ahead.drop(1), phone.backups())
    }

    @Test
    fun `nothing is deleted when the new file has got another name`() = runTest {
        val before = phone.addBackups(12)
        phone.documents.rename = { "$it.txt" }

        phone.save()
        assertEquals(before + "$NEW.txt", phone.backups())

        // Nobody has to remember the files that the app can never delete
        phone.documents.rename = { it }
        nextDay()
        phone.save()
        assertEquals(before.takeLast(9) + "$NEW.txt" + NEXT_DAY, phone.backups())
        assertEquals(10, phone.status().files.size)
    }

    @Test
    fun `a file that cannot be deleted does not hold up the others`() = runTest {
        val before = phone.addBackups(12)
        phone.documents.canDelete = false
        assertNotNull(phone.save())
        assertEquals(before + NEW, phone.backups())

        phone.documents.canDelete = true
        phone.save()
        assertEquals(10, phone.backups().size)
    }

    @Test
    fun `what the user has deleted does not count any more`() = runTest {
        val before = phone.addBackups(10)
        before.takeLast(3).forEach { phone.file(it).delete() }

        phone.save()

        assertEquals(before.take(7) + NEW, phone.backups())
        assertEquals(phone.backups().map(phone::addressOf), phone.status().files)
    }

    @Test
    fun `a folder of the user stays, also with the name of an old Backup`() = runTest {
        val before = phone.addBackups(10)
        phone.file(before.first()).delete()
        val picture = phone.file("${before.first()}/holiday.jpg")
        picture.parentFile!!.mkdir()
        picture.writeText("A beach")

        phone.save()

        assertEquals("A beach", picture.readText())
        assertEquals(before + NEW, phone.backups())
    }

    @Test
    fun `a folder that the user has replaced meanwhile stays as it is`() = runTest {
        val before = phone.addBackups(12)
        val other = ChosenFolder("${phone.documents.createFolder("Other")}", "Other")

        phone.saver.saveTo(phone.folder)
        phone.settings.saveBackupFolder(other).getOrThrow()
        phone.saver.deleteOlder(phone.folder)

        assertEquals(before + NEW, phone.backups())
        assertEquals(BackupStatus(other), phone.status())
    }

    @Test
    fun `what an interrupted one has left goes away, and does not count`() = runTest {
        val before = phone.addBackups(9)
        phone.addUnfinished("{ \"format\": \"monk-mode/gym-log\", ")

        phone.documents.canDelete = false
        phone.save()
        assertEquals(before + LEFT + NEW, phone.backups())
        assertEquals(setOf(phone.addressOf(LEFT)), phone.status().unfinished)

        phone.documents.canDelete = true
        nextDay()
        phone.save()
        assertEquals(before.drop(1) + NEW + NEXT_DAY, phone.backups())
        assertEquals(emptySet(), phone.status().unfinished)
    }

    @Test
    fun `what an interrupted one has left stays while it cannot be read, and does not count`() =
        runTest {
            val before = phone.addBackups(9)
            phone.addUnfinished("{ \"format\": \"monk-mode/gym-log\", ")

            phone.file(LEFT).setReadable(false)
            phone.save()
            assertEquals(before + LEFT + NEW, phone.backups())
            assertEquals(setOf(phone.addressOf(LEFT)), phone.status().unfinished)

            phone.file(LEFT).setReadable(true)
            nextDay()
            phone.save()
            assertEquals(before.drop(1) + NEW + NEXT_DAY, phone.backups())
        }

    @Test
    fun `an interrupted one that is complete after all counts`() = runTest {
        val before = phone.addBackups(9)
        val time = OffsetDateTime.now(phone.clock)
        phone.addUnfinished(encodeBackup(phone.phone.data.readAll(), time))

        phone.save()

        assertEquals(before.drop(1) + LEFT + NEW, phone.backups())
        assertEquals(emptySet(), phone.status().unfinished)
    }

    /** The app does not even know the address, as when it ends right after it has created the file. */
    @Test
    fun `files that nobody has seen complete push out no Backup`() = runTest {
        val before = phone.addBackups(10)
        phone.documents.rename = {
            phone.file(it).createNewFile()
            throw IOException("Lost by the test")
        }
        val empty = List(9) {
            nextDay()
            assertFails { phone.save() }
            automaticBackupName(phone.clock.time, emptyList())
        }

        phone.documents.rename = { it }
        nextDay()
        phone.save()

        val new = automaticBackupName(phone.clock.time, emptyList())
        assertEquals(before.drop(1) + empty + new, phone.backups())
    }

    @Test
    fun `whatever happens, the newest ten that have worked are there`() = runTest {
        val random = Random(29)
        val foreign = phone.addForeignBackups(10)
        val expected = mutableListOf<String>()
        repeat(60) {
            phone.clock.time = phone.clock.time.plusMinutes(random.nextLong(-1_000, 3_000))
            phone.documents.failsAfter = random.nextInt(300).takeIf { random.nextInt(3) == 0 }
            phone.documents.canDelete = random.nextInt(4) > 0
            phone.documents.listsTwice = random.nextBoolean()

            val taken = phone.backups()
            if (runCatching { phone.save() }.isSuccess) {
                expected += automaticBackupName(phone.clock.time, taken)
            }
        }
        phone.clock.time = phone.clock.time.plusYears(1)
        phone.documents.failsAfter = null
        phone.documents.canDelete = true
        phone.save()
        expected += automaticBackupName(phone.clock.time, emptyList())

        assertEquals((foreign + expected.takeLast(10)).sorted(), phone.backups())
        expected.takeLast(10).forEach { phone.assertHasLog(it) }
    }

    private suspend fun BackupTestPhone.save() =
        saver.saveTo(folder).also { saver.deleteOlder(folder) }

    private fun nextDay() {
        phone.clock.time = phone.clock.time.plusDays(1)
    }

    private suspend fun BackupTestPhone.addUnfinished(content: String) {
        file(LEFT).writeText(content)
        val address = addressOf(LEFT)
        settings.changeBackup {
            it.copy(files = it.files + address, unfinished = it.unfinished + address)
        }.getOrThrow()
    }
}
