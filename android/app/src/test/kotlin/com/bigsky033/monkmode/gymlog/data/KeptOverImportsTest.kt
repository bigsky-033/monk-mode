package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.BackupSummary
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

/** What a restore brings back after more than one import. */
@RunWith(RobolectricTestRunner::class)
class KeptOverImportsTest {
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

    /** Whoever has chosen the wrong file chooses the right one next. */
    @Test
    fun `a second import keeps the data from before the first one`() = runTest {
        phone.edit("Back squat")
        val before = phone.content()
        imports.import(phone.file(phone.log("Wall sit")))

        assertEquals(Kept.Older, imports.import(phone.file(phone.log("Elliptical"))))
        assertEquals(Kept.Older, imports.import(phone.file(phone.log("Back squat"))))

        imports.restore()
        assertEquals(before, phone.content())
    }

    @Test
    fun `after a change, a second import keeps the data with the change`() = runTest {
        phone.edit("Back squat")
        imports.import(phone.file(phone.log("Wall sit")))
        phone.edit("Elliptical")
        val before = phone.content()

        val kept = imports.import(phone.file(phone.log("Air squat")))

        assertEquals(Kept.NowInsteadOfOlder, kept)
        imports.restore()
        assertEquals(before, phone.content())
    }

    /** The user only looks at the wrong file. Its Workout in progress is an old one, so the app finishes it meanwhile. */
    @Test
    fun `what the app does by itself does not cost the data from before`() = runTest {
        phone.edit("Back squat")
        val before = phone.content()
        val wrong = phone.log("Wall sit", daysAgo = 2, isDone = true)
        val alsoWrong = phone.log("Elliptical", daysAgo = 1, isDone = true)
        imports.import(phone.file(wrong))
        val forgotten = phone.workouts.finishForgotten(onScreen = null).getOrThrow()
        assertEquals(1, forgotten.size)
        assertEquals(Kept.Older, imports.import(phone.file(alsoWrong)))

        phone.workouts.bringBack(phone.workouts.finishForgotten(onScreen = null).getOrThrow())

        val kept = imports.import(phone.file(phone.log("Air squat")))
        assertEquals(Kept.Older, kept)
        imports.restore()
        assertEquals(before, phone.content())
    }

    @Test
    fun `a Set that the user has only added is worth more than the older data`() = runTest {
        phone.edit("Back squat")
        imports.import(phone.file(phone.log("Wall sit", daysAgo = 2, isDone = true)))
        phone.workouts.edit(phone.clock.time.toLocalDate().minusDays(2)) { workout ->
            val entry = workout!!.entries.single()
            val added = entry.sets.single().copy(id = "added", performed = false)
            workout.copy(entries = listOf(entry.copy(sets = entry.sets + added)))
        }.getOrThrow()
        val before = phone.content()

        val question = phone.file(phone.log("Air squat")).let {
            imports.read(it)
            imports.question()
        }

        assertEquals(Kept.NowInsteadOfOlder, question.kept)
        // So the user knows what goes away
        val older = BackupSummary(exercises = 1, routines = 0, workouts = 0, dates = null)
        assertEquals(older, question.previousData?.content)
        imports.replace(question)
        imports.end()
        imports.restore()
        assertEquals(before, phone.content())
    }

    @Test
    fun `an import after a restore keeps what was restored`() = runTest {
        phone.edit("Back squat")
        val before = phone.content()
        val file = phone.file(phone.log("Wall sit"))
        imports.import(file)
        imports.restore()

        assertEquals(Kept.NowInsteadOfOlder, imports.import(file))
        imports.restore()
        assertEquals(before, phone.content())

        // Twice back leads to what came from the file. So the data from before stays the Previous Data.
        imports.restore()
        assertEquals(Replacement.Restore, imports.previousData.value?.replacement)
        assertEquals(Kept.Older, imports.import(phone.file(phone.log("Elliptical"))))
        assertEquals(Replacement.Import, imports.previousData.value?.replacement)
        imports.restore()
        assertEquals(before, phone.content())
    }

    @Test
    fun `an empty gym log never becomes the Previous Data`() = runTest {
        assertEquals(Kept.Nothing, imports.import(phone.file(phone.log("Wall sit"))))
        assertNull(imports.previousData.value)

        val before = phone.content()
        assertEquals(
            Kept.Now,
            imports.import(phone.file(Backup(emptyList(), emptyList(), emptyList())))
        )
        assertEquals(Kept.Nothing, imports.import(phone.file(phone.log("Elliptical"))))

        imports.restore()
        assertEquals(before, phone.content())
    }
}
