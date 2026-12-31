package com.bigsky033.monkmode.gymlog.data

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class BackupFolderTest {
    @get:Rule
    val phone = TemporaryFolder()

    private lateinit var documents: TestDocuments
    private lateinit var folder: BackupFolder

    @BeforeTest
    fun start() {
        documents = TestDocuments.start(phone.root)
        folder = open("Backups")
    }

    private fun open(name: String) = BackupFolder(
        RuntimeEnvironment.getApplication().contentResolver,
        documents.createFolder(name)
    )

    @Test
    fun `finds what is in the folder itself, and tells files from folders`() {
        documents.file("Backups/a.json").writeText("a")
        documents.file("Backups/b.json/c.json").mkdirs()
        documents.file("d.json").writeText("d")

        val found = folder.content().associate { it.name to it.isFile }

        assertEquals(mapOf("a.json" to true, "b.json" to false), found)
        assertEquals("Backups", folder.name())
    }

    @Test
    fun `writes a new file, reads it and deletes it`() {
        val file = folder.create("a.json")
        folder.write(file) { it.write("벨트 없이".toByteArray()) }

        assertEquals("벨트 없이", documents.file("Backups/a.json").readText())
        assertEquals("벨트 없이", folder.read(file).use { it.readBytes() }.decodeToString())
        assertEquals(listOf(file), folder.content().map { it.address })

        assertTrue(folder.delete(file))
        assertEquals(emptyList(), folder.content())
    }

    @Test
    fun `a folder that is gone is not an empty one`() {
        documents.file("Backups").delete()
        assertFailsWith<Exception> { folder.content() }

        documents.file("Backups").writeText("a file with the same name")
        assertFailsWith<Exception> { folder.content() }
    }

    @Test
    fun `has access until it is given back, and only to the same folder`() {
        assertFalse(folder.hasAccess)

        folder.keepAccess()

        assertTrue(folder.hasAccess)
        assertFalse(open("Other").hasAccess)
        folder.giveAccessBack()
        assertFalse(folder.hasAccess)
    }
}
