package com.bigsky033.monkmode.gymlog.data

import android.content.ContentResolver
import android.net.Uri
import com.bigsky033.monkmode.gymlog.domain.DecodedBackup
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.ExerciseUse
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.decodeBackup
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import java.util.concurrent.CountDownLatch
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowContentResolver

private const val NEW = "gym-log-auto-20300514-190000.json"
private const val NEXT = "gym-log-auto-20300514-190001.json"

@RunWith(RobolectricTestRunner::class)
class AutomaticBackupsTest {
    @get:Rule
    val root = TemporaryFolder()

    private lateinit var phone: BackupTestPhone
    private lateinit var backups: AutomaticBackups

    @BeforeTest
    fun start() {
        phone = BackupTestPhone(root.root)
        backups = phone.start()
    }

    @AfterTest
    fun close() {
        ForgetfulPhone.keepsAccess = true
        phone.close()
    }

    @Test
    fun `a Backup is saved after a Finish, with everything the user has done before`() = runTest {
        choose(phone.address)
        val mayBeSaved = CompletableDeferred<Unit>()
        launch { phone.phone.writes.run { mayBeSaved.await() } }
        testScheduler.runCurrent()
        val last = launch { phone.phone.edit("Back squat") }
        testScheduler.runCurrent()

        phone.finished.add()
        mayBeSaved.complete(Unit)
        last.join()

        assertEquals(phone.clock.instant(), waitFor { it.lastSaved != null }.lastSaved)
        assertEquals(listOf(NEW), phone.backups())
        phone.assertHasLog(NEW)
        assertNull(backups.failure.value)
    }

    @Test
    fun `Sets with the numbers of last time are in a Backup without a tick`() = runTest {
        val app = phone.phone
        val squat = newExercise("Back squat", ExerciseType.WeightAndReps, WeightUnit.Kg)
        app.catalog.save(squat).getOrThrow()
        val lastTime = app.log("Back squat", isDone = true).workouts.single().workout.entries
            .map { it.copy(exerciseId = squat.id) }
        val filledIn = Workout(phone.clock.time.toLocalDate()).add(squat, lastTime)
        app.workouts.edit(filledIn.date) { filledIn }.getOrThrow()

        choose(phone.address)

        phone.assertHasLog(NEW)
        val file = assertIs<DecodedBackup.Complete>(decodeBackup { phone.file(NEW).inputStream() })
        val set = file.backup.workouts.single().workout.entries.single().sets.single()
        assertEquals(lastTime.single().sets.single().values, set.values)
        assertFalse(set.performed)
    }

    /** What is not saved yet comes into a Backup, too. */
    @Test
    fun `a deleted Exercise is in no later Backup, also when something was unsaved`() = runTest {
        val app = phone.phone
        val squat = newExercise("Back squat", ExerciseType.Done, WeightUnit.Kg)
        val sit = newExercise("Wall sit", ExerciseType.Done, WeightUnit.Kg)
        listOf(squat, sit).forEach { app.catalog.save(it).getOrThrow() }
        val workout = Workout(phone.clock.time.toLocalDate()).add(squat).add(sit)
        val routine = newRoutine("Squat day").add(squat).add(sit)
        app.workouts.edit(workout.date) { workout }.getOrThrow()
        app.routines.add(routine).getOrThrow()
        app.workouts.setUnsaved(workout.add(squat).add(sit))
        app.routines.setUnsaved(routine.add(squat).add(sit))
        choose(phone.address)
        assertTrue(squat.id in phone.file(NEW).readText())

        val use = app.catalog.observeUse(squat.id).first()
        assertEquals(ExerciseUse(workouts = 1, sets = 2, routines = 1), use)
        assertEquals(Result.success(true), app.catalog.delete(squat.id, confirmed = use))
        phone.clock.time = phone.clock.time.plusSeconds(1)
        phone.finished.add()

        waitFor { it.lastSaved == phone.clock.instant() }
        assertFalse(squat.id in phone.file(NEXT).readText())
        phone.assertHasLog(NEXT)
        val content = app.data.readAll()
        assertEquals(listOf(sit), content.exercises)
        val entries = content.workouts.single().workout.entries.map { it.exerciseId } +
            content.routines.single().entries.map { it.exerciseId }
        assertEquals(List(4) { sit.id }, entries)
    }

    @Test
    fun `a chosen folder gets a first Backup at once`() = runTest {
        phone.phone.edit("Back squat")

        choose(phone.address)

        assertEquals(ChosenFolder("${phone.address}", "Backups"), phone.status().folder)
        assertEquals(phone.clock.instant(), phone.status().lastSaved)
        phone.assertHasLog(NEW)
    }

    @Test
    fun `several quick Finishes lead to one Backup, and to one more that has all of them`() =
        runTest {
            choose(phone.address)
            val isWriting = CountDownLatch(1)
            val mayGoOn = CountDownLatch(1)
            phone.documents.onRead = {
                isWriting.countDown()
                mayGoOn.await()
            }
            phone.finish("Back squat")
            isWriting.await()
            listOf("Wall sit", "Elliptical", "Air squat").forEach { phone.finish(it) }
            phone.clock.time = phone.clock.time.plusSeconds(1)
            mayGoOn.countDown()

            waitFor { it.lastSaved == phone.clock.instant() }

            assertEquals(listOf(NEW, NEXT), phone.backups())
            phone.assertHasLog(NEXT)
        }

    @Test
    fun `a folder that is gone is a trouble until another one works`() = runTest {
        phone.phone.edit("Back squat")
        choose(phone.address)
        val lastSaved = assertNotNull(phone.status().lastSaved)
        phone.documents.file("Backups").deleteRecursively()
        phone.clock.time = phone.clock.time.plusDays(1)

        phone.finish("Wall sit")

        assertEquals(BackupTrouble.FolderLost, backups.failure.first { it != null })
        val status = phone.status()
        assertEquals(BackupTrouble.FolderLost, status.trouble)
        assertEquals(lastSaved, status.lastSaved)
        backups.clearFailure()
        assertNull(backups.failure.value)

        choose(phone.documents.createFolder("Other"))
        assertEquals("Other", phone.status().folder?.name)
        assertEquals(phone.clock.instant(), phone.status().lastSaved)
        assertNull(phone.status().trouble)
        assertEquals(1, phone.documents.file("Other").list()!!.size)
        assertFalse(phone.folder.hasAccess)
        assertNull(backups.failure.value)
    }

    @Test
    fun `all Backups of an earlier installation are still there after eleven Finishes`() = runTest {
        val earlier = phone.addForeignBackups(10)
        choose(phone.address)

        finishOften(11)

        assertEquals(earlier, phone.backups().filter { it in earlier })
        assertEquals(20, phone.backups().size)
    }

    /** Android has brought back the settings, but not the access. */
    @Test
    fun `also when the app still knows them from Android's own backup`() = runTest {
        phone.chooseFolder()
        val earlier = phone.addBackups(10)
        phone.folder.giveAccessBack()
        choose(phone.address)

        finishOften(11)

        assertEquals(earlier, phone.backups().filter { it in earlier })
        assertEquals(20, phone.backups().size)
    }

    /** A Forgotten Workout, because Finish also reads whether to offer a folder. Only one read fails here. */
    @Test
    fun `when the settings cannot be read, the user hears that there is no Backup`() = runTest {
        phone.chooseFolder()
        phone.phone.edit("Back squat")
        val file = FailingOnce(phone.settingsFile)
        val finished = FinishedWorkouts()
        backups = phone.start(SettingsStore(file, phone.phone.writes), finished)
        file.isFailing = true

        finished.addForgotten()

        assertEquals(BackupTrouble.NotSaved, backups.failure.first { it != null })
        assertEquals(emptyList(), phone.backups())
        finished.addForgotten()
        waitFor { it.lastSaved != null }
    }

    /** Nobody knows then whether they are from before. */
    @Test
    fun `also when the settings cannot be read while the user chooses the folder`() = runTest {
        phone.chooseFolder()
        val earlier = phone.addBackups(10)
        phone.folder.giveAccessBack()
        val file = FailingOnce(phone.settingsFile)
        val finished = FinishedWorkouts()
        backups = phone.start(SettingsStore(file, phone.phone.writes), finished)
        file.isFailing = true
        choose(phone.address)
        assertFalse(file.isFailing)

        phone.phone.edit("Back squat")
        repeat(11) {
            phone.clock.time = phone.clock.time.plusDays(1)
            finished.add()
            waitFor { it.lastSaved == phone.clock.instant() }
        }
        waitFor { it.files.size == 10 }

        assertEquals(earlier, phone.backups().filter { it in earlier })
        assertEquals(20, phone.backups().size)
    }

    private suspend fun finishOften(count: Int) {
        repeat(count) {
            phone.clock.time = phone.clock.time.plusDays(1)
            phone.finish("Back squat")
            waitFor { it.lastSaved == phone.clock.instant() }
        }
        // The deleting comes after that
        waitFor { it.files.size == 10 }
    }

    @Test
    fun `the same folder again keeps the time of the last one and its files`() = runTest {
        phone.phone.edit("Back squat")
        choose(phone.address)
        val before = phone.status()
        phone.documents.isFull = true

        choose(phone.address)

        assertEquals(before.copy(trouble = BackupTrouble.NotSaved), phone.status())
        assertTrue(phone.folder.hasAccess)
    }

    @Test
    fun `slow deleting is no trouble, and the next one makes up for it`() = runTest {
        phone.chooseFolder()
        val before = phone.addBackups(12)
        phone.phone.edit("Back squat")
        backups.limit = 1.seconds
        val mayGoOn = CountDownLatch(1)
        phone.documents.onDelete = { mayGoOn.await() }

        choose(phone.address)

        assertEquals(before + NEW, phone.backups())
        assertEquals(phone.clock.instant(), phone.status().lastSaved)
        assertNull(phone.status().trouble)
        assertNull(backups.failure.value)

        phone.documents.onDelete = {}
        mayGoOn.countDown()
        phone.clock.time = phone.clock.time.plusSeconds(1)
        choose(phone.address)
        assertEquals(before.takeLast(8) + NEW + NEXT, phone.backups())
    }

    @Test
    fun `only one is saved at a time`() = runTest {
        phone.phone.edit("Back squat")
        val hold = holdNextBackup()
        val first = backups.choose(phone.address)
        hold.isReached.await()

        val second = backups.choose(phone.address)
        // Long enough to create a file
        withContext(Dispatchers.IO) { delay(300) }
        assertEquals(listOf(NEW), phone.backups())

        hold.mayGoOn.countDown()
        joinAll(first, second)
        assertEquals(listOf(NEW, NEXT), phone.backups())
    }

    @Test
    fun `how it went in the folder before says nothing about the new one`() = runTest {
        phone.phone.edit("Back squat")
        val hold = holdNextBackup()
        val first = backups.choose(phone.address)
        hold.isReached.await()

        val other = phone.documents.createFolder("Other")
        val second = backups.choose(other)
        waitFor { it.folder?.address == "$other" }
        // The first one is written already
        phone.documents.isReadOnly = true
        hold.mayGoOn.countDown()
        joinAll(first, second)

        val expected =
            BackupStatus(ChosenFolder("$other", "Other"), trouble = BackupTrouble.NotSaved)
        assertEquals(expected, phone.status())
        assertEquals(listOf(NEW), phone.backups())
        assertFalse(phone.folder.hasAccess)
    }

    @Test
    fun `after turning them off, everything in the folder stays, and nothing new comes`() =
        runTest {
            phone.chooseFolder()
            val before = phone.addBackups(12)
            phone.finish("Back squat")
            waitFor { it.lastSaved != null && it.files.size == 10 }
            phone.documents.isFull = true
            phone.finish("Wall sit")
            backups.failure.first { it != null }
            phone.documents.isFull = false

            backups.turnOff().join()

            assertEquals(BackupStatus(), phone.status())
            assertNull(backups.failure.value)
            assertFalse(phone.folder.hasAccess)
            phone.finish("Elliptical")
            backups.tryAgain().join()
            withContext(Dispatchers.IO) { delay(200) }
            assertFalse(backups.isOffering.value)
            assertEquals(before.takeLast(9) + NEW, phone.backups())

            choose(phone.address)
            assertEquals(before.takeLast(9) + NEW + NEXT, phone.backups())
            assertEquals(listOf(phone.addressOf(NEXT)), phone.status().files)
        }

    @Test
    fun `one that fails after turning them off says nothing`() = runTest {
        phone.phone.edit("Back squat")
        val hold = holdNextBackup()
        val running = backups.choose(phone.address)
        hold.isReached.await()

        val turnOff = backups.turnOff()
        waitFor { it.folder == null }
        assertTrue(phone.folder.hasAccess)
        phone.documents.file("Backups/$NEW").writeText("Broken by the test")
        hold.mayGoOn.countDown()
        joinAll(running, turnOff)

        assertEquals(BackupStatus(), phone.status())
        assertNull(backups.failure.value)
        assertFalse(phone.folder.hasAccess)
        assertEquals(emptyList(), phone.backups())
    }

    @Test
    fun `whoever turns them off and chooses the folder again at once still has it`() = runTest {
        phone.phone.edit("Back squat")
        val hold = holdNextBackup()
        val running = backups.choose(phone.address)
        hold.isReached.await()

        val turnOff = backups.turnOff()
        waitFor { it.folder == null }
        val again = backups.choose(phone.address)
        waitFor { it.folder != null }
        hold.mayGoOn.countDown()
        joinAll(running, turnOff, again)

        assertTrue(phone.folder.hasAccess)
        assertEquals(phone.clock.instant(), phone.status().lastSaved)
        assertNull(phone.status().trouble)
    }

    private class Hold {
        val isReached = CountDownLatch(1)
        val mayGoOn = CountDownLatch(1)
    }

    /** The next Backup writes its file, and then waits before it reads it back. */
    private fun holdNextBackup() = Hold().also { hold ->
        phone.documents.onRead = {
            phone.documents.onRead = {}
            hold.isReached.countDown()
            hold.mayGoOn.await()
        }
    }

    @Test
    fun `whatever the app behind the folder does, it is only a trouble`() = runTest {
        phone.phone.edit("Back squat")
        choose(phone.address)
        val before = phone.backups()
        val documents = phone.documents
        val troubles = listOf<(Boolean) -> Unit>(
            { documents.isFull = it },
            { documents.onRead = { if (it) throw StackOverflowError("Broken by the test") } },
            { documents.rename = { name -> if (it) throw OutOfMemoryError() else name } }
        )
        troubles.forEach { hasTrouble ->
            hasTrouble(true)
            phone.finish("Wall sit")
            assertEquals(BackupTrouble.NotSaved, backups.failure.first { it != null })
            assertEquals(before, phone.backups())
            backups.clearFailure()
            hasTrouble(false)
        }

        phone.finish("Elliptical")
        waitFor { it.trouble == null }
        assertEquals(before.size + 1, phone.backups().size)
    }

    @Test
    fun `a folder that never answers does not hold up the next Backup or an import`() = runTest {
        choose(phone.address)
        backups.limit = 300.milliseconds
        val isStuck = CountDownLatch(1)
        val never = CountDownLatch(1)
        phone.documents.onRead = {
            isStuck.countDown()
            never.await()
        }
        phone.finish("Back squat")
        isStuck.await()
        val import = phone.phone.file(phone.phone.log("Wall sit"))
        phone.documents.onRead = {}

        phone.imports.import(import)

        assertEquals(BackupTrouble.NotSaved, backups.failure.first { it != null })
        backups.limit = 1.minutes
        phone.finish("Elliptical")
        waitFor { it.trouble == null && it.lastSaved != null }
        // It answers after all, with a Backup of the gym log from before the import
        never.countDown()
        while (NEW in phone.backups()) Thread.sleep(5)
        assertEquals(listOf(NEXT), phone.backups())
        phone.assertHasLog(NEXT)
    }

    @Test
    fun `a Finish during an import is saved when the import is over`() = runTest {
        phone.phone.edit("Back squat")
        choose(phone.address)
        phone.imports.read(phone.phone.file(phone.phone.log("Wall sit")))
        val question = phone.imports.question()

        phone.clock.time = phone.clock.time.plusSeconds(1)
        phone.finished.add()
        phone.imports.replace(question)
        phone.imports.end()

        waitFor { it.lastSaved == phone.clock.instant() }
        assertEquals("Wall sit", phone.phone.content().exercises.single().name)
        phone.assertHasLog(NEXT)
    }

    @Test
    fun `without a folder, only the first Finish asks for one, also after a restart`() = runTest {
        assertFalse(backups.isOffering.value)
        phone.finish("Back squat")
        backups.isOffering.first { it }
        backups.closeOffer()

        val finished = FinishedWorkouts()
        val restarted = phone.start(finished = finished)
        listOf(phone.finished to backups, finished to restarted).forEach { (finish, backups) ->
            finish.add()
            // Long enough to look into the settings many times
            withContext(Dispatchers.IO) { delay(200) }
            assertFalse(backups.isOffering.value)
        }

        assertEquals(BackupStatus(), phone.status())
        assertEquals(emptyList(), phone.backups())
        assertNull(backups.failure.value)
    }

    @Test
    fun `a Forgotten Workout does not ask for a folder, and the next Finish does`() = runTest {
        phone.finished.addForgotten()
        // Long enough to look into the settings many times
        withContext(Dispatchers.IO) { delay(200) }
        assertFalse(backups.isOffering.value)

        phone.finished.add()
        backups.isOffering.first { it }
    }

    @Test
    fun `a Backup is saved after a Forgotten Workout, too`() = runTest {
        choose(phone.address)
        phone.clock.time = phone.clock.time.plusSeconds(1)

        phone.phone.edit("Back squat")
        phone.finished.addForgotten()

        waitFor { it.lastSaved == phone.clock.instant() }
        phone.assertHasLog(NEXT)
    }

    @Test
    fun `the folder is not offered to somebody who has one`() = runTest {
        choose(phone.address)
        phone.finish("Back squat")
        waitFor { it.lastSaved != null }

        assertFalse(backups.isOffering.value)
    }

    @Test
    fun `a trouble that cannot be stored is known as long as the app runs`() = runTest {
        val settings = SettingsStore(FullStorage(phone.settingsFile), phone.phone.writes)
        choose(phone.address)
        phone.phone.edit("Back squat")
        val finished = FinishedWorkouts()
        backups = phone.start(settings, finished)
        phone.documents.isFull = true

        finished.add()

        assertEquals(BackupTrouble.NotSaved, backups.failure.first { it != null })
        assertNull(phone.status().trouble)
        assertEquals(BackupTrouble.NotSaved, backups.status.first().trouble)
        assertNull(phone.phone.writes.failure.value)
    }

    @Test
    @Config(shadows = [ForgetfulPhone::class])
    fun `a folder whose access cannot be kept is not chosen`() = runTest {
        choose(phone.address)
        ForgetfulPhone.keepsAccess = false

        choose(phone.documents.createFolder("Other"))

        assertEquals(BackupTrouble.FolderLost, backups.failure.value)
        assertEquals("${phone.address}", phone.status().folder?.address)
        assertTrue(phone.folder.hasAccess)
    }

    @Test
    fun `a folder that cannot be stored is not chosen, and the user hears of it`() = runTest {
        val writes = phone.phone.writes
        backups = phone.start(SettingsStore(FullStorage(phone.settingsFile), writes))
        phone.folder.giveAccessBack()

        choose(phone.address)

        assertNotNull(writes.failure.value)
        assertEquals(BackupStatus(), phone.status())
        assertFalse(phone.folder.hasAccess)
    }

    /** The user chooses it, and its first Backup is done, if there is something in the gym log. */
    private suspend fun choose(address: Uri) = backups.choose(address).join()

    private suspend fun waitFor(isReached: (BackupStatus) -> Boolean) =
        phone.settings.backup.first(isReached)
}

/** Android refuses to keep an access that nobody has given. Robolectric does not. */
@Implements(ContentResolver::class)
class ForgetfulPhone : ShadowContentResolver() {
    @Implementation
    override fun takePersistableUriPermission(uri: Uri, modeFlags: Int) {
        if (!keepsAccess) throw SecurityException("Refused by the test")
        super.takePersistableUriPermission(uri, modeFlags)
    }

    companion object {
        var keepsAccess = true
    }
}
