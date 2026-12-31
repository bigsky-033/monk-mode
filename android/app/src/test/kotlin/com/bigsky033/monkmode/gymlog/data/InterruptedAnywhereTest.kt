package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.DecodedBackup
import com.bigsky033.monkmode.gymlog.domain.asInFile
import com.bigsky033.monkmode.gymlog.domain.decodeBackup
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Goes through all files that the end of the app can leave behind, for every kind of replacement. */
@RunWith(RobolectricTestRunner::class)
class InterruptedAnywhereTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val empty = Backup(emptyList(), emptyList(), emptyList())

    /** The gym log and the Previous Data that the user has. */
    private data class Data(val log: Backup, val previous: Backup?)

    @Test
    fun `the first import`() = runTest { interrupt(Replacement.Import) {} }

    @Test
    fun `an import after a change`() = runTest {
        interrupt(Replacement.Import) {
            import(phone.log("Wall sit"))
            phone.edit("Elliptical")
        }
    }

    @Test
    fun `more imports without a change`() = runTest {
        interrupt(Replacement.Import) { import(phone.log("Wall sit")) }
        interrupt(Replacement.Import) {
            import(phone.log("Wall sit"))
            import(phone.log("Elliptical"))
        }
    }

    @Test
    fun `a restore`() = runTest {
        interrupt(Replacement.Restore) { import(phone.log("Wall sit")) }
        interrupt(Replacement.Restore) {
            import(phone.log("Wall sit"))
            import(phone.log("Elliptical"))
            phone.edit("Air squat")
        }
    }

    @Test
    fun `while the gym log is empty`() = runTest {
        interrupt(Replacement.Import) { import(empty) }
        interrupt(Replacement.Restore) { import(empty) }
    }

    @Test
    fun `an import after a restore`() = runTest {
        interrupt(Replacement.Import) {
            import(phone.log("Wall sit"))
            phone.start().restore()
        }
        interrupt(Replacement.Import) {
            import(phone.log("Wall sit"))
            repeat(2) { phone.start().restore() }
        }
    }

    private class History(val phone: ImportTestPhone) {
        val files = PreviousDataFiles(phone.context, phone.clock)

        suspend fun import(new: Backup) = phone.start().import(phone.file(new))

        suspend fun data(): Data {
            val last = phone.data.replacements()
            val previous = files.find(last)?.let { decodeBackup { files.open(last) } }
            return Data(
                phone.content(),
                previous?.let { assertIs<DecodedBackup.Complete>(it).backup.asInFile() }
            )
        }

        fun read() =
            phone.previousData.listFiles().orEmpty().associate { it.name to it.readBytes() }

        fun write(files: Map<String, ByteArray>) {
            phone.previousData.deleteRecursively()
            phone.previousData.mkdirs()
            files.forEach { (name, content) -> File(phone.previousData, name).writeBytes(content) }
        }

        /** Two starts, because the first one can also end too early. */
        suspend fun assertHas(expected: Data, isInterrupted: Boolean, state: String) {
            val first = phone.start().also { it.end() }
            assertEquals(isInterrupted, first.failure.value != null, state)
            assertEquals(null, phone.start().also { it.end() }.failure.value, state)
            assertEquals(expected, data(), state)
        }
    }

    /** After [before], ends the app at every moment of a [replacement]. */
    private suspend fun interrupt(replacement: Replacement, before: suspend History.() -> Unit) {
        val phone = ImportTestPhone(folder.newFolder())
        phone.previousData.deleteRecursively()
        val history = History(phone)
        phone.edit("Back squat")
        history.before()
        val old = history.data()
        val oldFiles = history.read()
        val new = when (replacement) {
            Replacement.Import -> phone.log("Air squat")
            Replacement.Restore -> old.previous!!
        }
        val next = phone.data.replacements() + 1
        history.files.keep(phone.data.readAll(), new, replacement, next)

        // The database has not changed yet. The file that is being written can be empty, half or complete.
        val (notes, copy) = listOf("$next.notes", "$next.json").map { name ->
            history.read()[name]?.let { name to it }
        }
        val unfinished = listOfNotNull(notes, copy).flatMapIndexed { index, (name, content) ->
            listOf(0, content.size / 2, content.size).map { size ->
                listOfNotNull(notes).take(index).toMap() + (name to content.copyOf(size))
            }
        }
        (unfinished + listOf(emptyMap()) + listOfNotNull(copy).map { mapOf(it) }).forEach {
            history.write(oldFiles + it)
            val state = "before: ${it.mapValues { (_, content) -> content.size }}"
            history.assertHas(old, isInterrupted = it.isNotEmpty(), state)
        }

        // Now it has. The files of before are deleted one after the other, in any order.
        history.write(oldFiles)
        phone.data.replaceAll(new) { now, number ->
            history.files.keep(now, new, replacement, number)
        }
        val files = history.read()
        val expected = Data(new.asInFile(), if (copy != null) old.log else old.previous)
        val outdated = history.files.findOutdated(next).map { it.name }
        for (gone in outdated.fold(listOf(emptySet<String>())) { sets, name ->
            sets + sets.map { it + name }
        }) {
            history.write(files - gone)
            history.assertHas(expected, isInterrupted = false, state = "after, without $gone")
        }
        phone.close()
    }
}
