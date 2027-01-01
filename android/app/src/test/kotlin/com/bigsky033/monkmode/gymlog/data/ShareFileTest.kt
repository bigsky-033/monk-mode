package com.bigsky033.monkmode.gymlog.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileNotFoundException
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ShareFileTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val files = ExportFiles(context)
    private val folder = File(context.cacheDir, "shared")
    private val text = "벨트 없이 💪 \"천천히\"\n"
    private val content = contentOf(text)

    @BeforeTest
    fun start() = forgetSharedFolder()

    @Test
    fun `another app gets the whole text, and the name of the file`() = runTest {
        val address = assertNotNull(files.share("gym-log.json") { content })

        assertEquals("gym-log.json", address.lastPathSegment)
        assertEquals("application/json", context.contentResolver.getType(address))
        assertEquals(text, read(address))
    }

    @Test
    fun `the files of earlier shares go away`() = runTest {
        val first = assertNotNull(files.share("first.json") { content })

        files.share("second.json") { content }

        assertEquals(listOf("second.json"), folder.list().orEmpty().toList())
        assertFailsWith<FileNotFoundException> { read(first) }
    }

    @Test
    fun `nothing is shared and nothing stays when it fails`() = runTest {
        files.share("first.json") { content }

        assertNull(files.share("no such folder/second.json") { content })

        assertFalse(folder.exists())
        assertEquals(ExportFailure.NotShared, files.failure.value)

        files.share("first.json") { content }
        assertNull(files.share("second.json") { throw OutOfMemoryError() })
        assertFalse(folder.exists())
        assertEquals(ExportFailure.NotMade, files.failure.value)
    }

    @Test
    fun `a second share waits, so that it does not remove the file of the first one too early`() =
        runTest {
            val mayGoOn = CompletableDeferred<Unit>()
            val order = mutableListOf<String>()
            val first = launch(start = CoroutineStart.UNDISPATCHED) {
                files.share("first.json") {
                    mayGoOn.await()
                    order += "first"
                    content
                }
            }
            val second = launch(start = CoroutineStart.UNDISPATCHED) {
                files.share("second.json") {
                    order += folder.list().orEmpty()
                    order += "second"
                    content
                }
            }
            // Enough for a second one that does not wait
            withContext(Dispatchers.Default) { delay(200) }
            mayGoOn.complete(Unit)
            joinAll(first, second)

            assertEquals(listOf("first", "second"), order)
            assertEquals(listOf("second.json"), folder.list().orEmpty().toList())
        }

    @Test
    fun `an app can only read what the user shares with it`() {
        val authority = "${context.packageName}.shared"
        val provider = assertNotNull(context.packageManager.resolveContentProvider(authority, 0))

        assertFalse(provider.exported)
        assertTrue(provider.grantUriPermissions)
        // This one works, so the others fail because of their place
        FileProvider.getUriForFile(context, authority, File(folder, "gym-log.json"))
        val others = listOf(
            context.getDatabasePath("gym-log.db"),
            File(context.filesDir, "datastore/settings.preferences_pb"),
            File(context.cacheDir, "other.json"),
            File(context.cacheDir, "shared/../other.json")
        )
        others.forEach {
            assertFailsWith<IllegalArgumentException>("$it") {
                FileProvider.getUriForFile(context, authority, it)
            }
        }
    }

    private fun read(address: Uri) =
        assertNotNull(context.contentResolver.openInputStream(address)).use {
            it.readBytes().decodeToString()
        }
}
