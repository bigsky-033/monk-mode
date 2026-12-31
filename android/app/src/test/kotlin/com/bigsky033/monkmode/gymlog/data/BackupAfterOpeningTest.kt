package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.finish
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val NEW = "gym-log-auto-20300514-190000.json"

/** Each time the user opens the app, it makes up for a Backup that is missing. Nobody hears of it. */
@RunWith(RobolectricTestRunner::class)
class BackupAfterOpeningTest {
    @get:Rule
    val root = TemporaryFolder()

    private lateinit var phone: BackupTestPhone
    private lateinit var backups: AutomaticBackups
    private val evening = LocalDateTime.of(2030, 5, 14, 19, 0)

    @BeforeTest
    fun start() {
        phone = BackupTestPhone(root.root)
        backups = phone.start()
    }

    @AfterTest
    fun close() = phone.close()

    @Test
    fun `nothing is missing as long as nothing was finished since the last one`() = runTest {
        finishWorkout()
        backups.choose(phone.address).join()
        phone.clock.time = evening.plusDays(1)
        startWorkout()

        repeat(3) { backups.tryAgain().join() }

        assertEquals(listOf(NEW), phone.backups())
    }

    @Test
    fun `a Workout that was finished right before the app was ended gets its Backup`() = runTest {
        phone.phone.edit("Wall sit")
        backups.choose(phone.address).join()
        phone.clock.time = evening.plusDays(1)
        // Nobody has told of it any more
        finishWorkout()

        repeat(2) { phone.start().tryAgain().join() }

        assertEquals(listOf(NEW, NEW.replace("0514", "0515")), phone.backups())
        phone.assertHasLog(NEW.replace("0514", "0515"))
    }

    @Test
    fun `a trouble goes away by itself, and nobody hears of it while it lasts`() = runTest {
        phone.phone.edit("Back squat")
        phone.documents.isFull = true
        backups.choose(phone.address).join()
        assertEquals(BackupTrouble.NotSaved, backups.failure.value)
        backups.clearFailure()

        backups.tryAgain().join()
        assertNull(backups.failure.value)
        assertEquals(BackupTrouble.NotSaved, phone.status().trouble)

        phone.documents.isFull = false
        backups.tryAgain().join()
        assertNull(phone.status().trouble)
        assertEquals(phone.clock.instant(), phone.status().lastSaved)
        assertEquals(listOf(NEW), phone.backups())
    }

    /** Android has brought back the settings, but its own list of what the app may open is empty. */
    @Test
    fun `a new phone knows from the first start that it has no access to the folder`() = runTest {
        phone.phone.edit("Back squat")
        backups.choose(phone.address).join()
        val before = phone.status()
        phone.folder.giveAccessBack()

        backups.tryAgain().join()

        assertEquals(before.copy(trouble = BackupTrouble.FolderLost), phone.status())
        assertNull(backups.failure.value)
        assertEquals(listOf(NEW), phone.backups())
    }

    @Test
    fun `a Workout with a time from a wrong clock does not lead to a Backup each time`() = runTest {
        phone.clock.time = evening.plusYears(1)
        finishWorkout()
        phone.clock.time = evening
        backups.choose(phone.address).join()

        repeat(3) {
            phone.clock.time = phone.clock.time.plusDays(1)
            backups.tryAgain().join()
        }

        assertEquals(listOf(NEW), phone.backups())
    }

    @Test
    fun `nothing is missing when a running Backup already has the Workout`() = runTest {
        backups.choose(phone.address).join()
        val isWriting = CountDownLatch(1)
        val mayGoOn = CountDownLatch(1)
        phone.documents.onRead = {
            isWriting.countDown()
            mayGoOn.await()
        }
        finishWorkout()
        phone.finished.add()
        isWriting.await()

        val opening = backups.tryAgain()
        mayGoOn.countDown()
        opening.join()

        assertEquals(listOf(NEW), phone.backups())
    }

    @Test
    fun `nothing happens without a folder`() = runTest {
        finishWorkout()

        backups.tryAgain().join()

        assertEquals(BackupStatus(), phone.status())
    }

    private suspend fun finishWorkout() {
        val workout = phone.phone.log("Back squat", isDone = true)
        phone.phone.catalog.save(workout.exercises.single()).getOrThrow()
        val finished = workout.workouts.single().workout.finish()
        phone.phone.workouts.edit(finished.date) { finished }.getOrThrow()
    }

    private suspend fun startWorkout() {
        val date = phone.clock.time.toLocalDate()
        phone.phone.workouts.edit(date) { Workout(date) }.getOrThrow()
    }
}
