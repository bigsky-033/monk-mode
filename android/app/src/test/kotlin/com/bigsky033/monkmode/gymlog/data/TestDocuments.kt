package com.bigsky033.monkmode.gymlog.data

import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.Semaphore
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/**
 * The other app behind Android's file dialog and folder picker. It keeps its files in a folder of the computer, and a test
 * can tell it to have trouble. The ID of a file is its path in there.
 */
class TestDocuments : DocumentsProvider() {
    lateinit var folder: File

    /** Whether it refuses to open a file for writing. */
    var isReadOnly = false

    /** Whether it has no space left. Linux has a file for this, and every write to it fails. */
    var isFull = false

    /** After how many bytes writing fails, if it does. What came before is in the file. */
    var failsAfter: Int? = null

    /** Whether it only says at the end that something went wrong. */
    var failsOnClose = false

    /** While it is closed, everybody who wants to write has to wait. */
    val gate = Semaphore(1)

    /** Whether the content is not there when somebody reads it again. */
    var isForgetful = false

    /** What happens before somebody reads a file. */
    var onRead: () -> Unit = {}

    /** What happens before it deletes a file. */
    var onDelete: () -> Unit = {}

    var canDelete = true

    /** Whether it lists everything in a folder twice. */
    var listsTwice = false

    /** What happens before it does anything with a chosen folder. It can throw. */
    var beforeEachCall: () -> Unit = {}

    /** What it makes of the name of a new file in a chosen folder. */
    var rename: (String) -> String = { it }

    fun file(name: String) = File(folder, name)

    /** What the file dialog answers with. The file exists by then. */
    fun create(name: String): Uri {
        file(name).createNewFile()
        return DocumentsContract.buildDocumentUri(AUTHORITY, name).also { failLater(it, name) }
    }

    /** What the folder picker answers with. The folder exists by then. */
    fun createFolder(name: String): Uri {
        file(name).mkdirs()
        return DocumentsContract.buildTreeDocumentUri(AUTHORITY, name)
    }

    private fun failLater(address: Uri, name: String) {
        if (failsAfter == null && !failsOnClose) return
        shadowOf(context!!.contentResolver)
            .registerOutputStreamSupplier(address) { UnreliableStream(file(name)) }
    }

    private inner class UnreliableStream(file: File) : OutputStream() {
        private val stream = file.outputStream()
        private var taken = 0

        override fun write(byte: Int) {
            if (taken++ == failsAfter) throw IOException("Broken by the test")
            stream.write(byte)
        }

        override fun close() {
            stream.close()
            if (failsOnClose) throw IOException("Broken by the test")
        }
    }

    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?
    ): ParcelFileDescriptor {
        val isWrite = 'w' in mode
        if (isWrite) {
            gate.acquire()
            gate.release()
        }
        if (!isWrite) onRead()
        if (isWrite && isReadOnly) throw FileNotFoundException("Refused by the test")
        val file = when {
            isWrite && isFull -> File("/dev/full")
            !isWrite && isForgetful -> File("/dev/null")
            else -> file(documentId)
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }

    override fun deleteDocument(documentId: String) {
        onDelete()
        if (!canDelete) throw UnsupportedOperationException("Refused by the test")
        // As real ones do, a folder goes with everything that is in it
        file(documentId).deleteRecursively()
    }

    override fun onCreate() = true

    override fun queryRoots(projection: Array<out String>?): Cursor? = null

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor? {
        beforeEachCall()
        return list(listOf(file(documentId)).filter { it.exists() })
    }

    /** As some real ones, it does not say that the folder is gone. */
    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        beforeEachCall()
        val files = file(parentDocumentId).listFiles().orEmpty().toList()
        return list(if (listsTwice) files + files else files)
    }

    private fun list(files: List<File>) = MatrixCursor(
        arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE
        )
    ).apply {
        files.forEach {
            val type = if (it.isDirectory) Document.MIME_TYPE_DIR else "application/json"
            addRow(arrayOf(it.toRelativeString(folder), it.name, type))
        }
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String) =
        documentId.startsWith("$parentDocumentId/")

    override fun createDocument(
        parentDocumentId: String,
        mimeType: String,
        displayName: String
    ): String {
        beforeEachCall()
        val id = "$parentDocumentId/${rename(displayName)}"
        check(file(id).createNewFile()) { "Real ones find another name" }
        val tree = DocumentsContract.buildTreeDocumentUri(AUTHORITY, parentDocumentId)
        failLater(DocumentsContract.buildDocumentUriUsingTree(tree, id), id)
        return id
    }

    companion object {
        private const val AUTHORITY = "test.documents"

        fun start(folder: File): TestDocuments {
            val info = ProviderInfo().apply {
                authority = AUTHORITY
                exported = true
                grantUriPermissions = true
                readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
                writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
            }
            return Robolectric.buildContentProvider(TestDocuments::class.java).create(info).get()
                .also { it.folder = folder }
        }
    }
}
