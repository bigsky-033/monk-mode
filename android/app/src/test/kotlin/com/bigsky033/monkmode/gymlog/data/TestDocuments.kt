package com.bigsky033.monkmode.gymlog.data

import android.content.pm.ProviderInfo
import android.database.Cursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsProvider
import java.io.File
import java.io.FileNotFoundException
import org.robolectric.Robolectric

/**
 * The other app behind Android's file dialog. It keeps its files in a folder of the computer, and a test can tell it to
 * have trouble.
 */
class TestDocuments : DocumentsProvider() {
    lateinit var folder: File

    /** Whether it refuses to open a file for writing. */
    var isReadOnly = false

    /** Whether it has no space left. Linux has a file for this, and every write to it fails. */
    var isFull = false

    /** Whether the content is not there when somebody reads it again. */
    var isForgetful = false

    var canDelete = true

    fun file(name: String) = File(folder, name)

    /** What the file dialog answers with. The file exists by then. */
    fun create(name: String): Uri {
        file(name).createNewFile()
        return DocumentsContract.buildDocumentUri(AUTHORITY, name)
    }

    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?
    ): ParcelFileDescriptor {
        val isWrite = 'w' in mode
        if (isWrite && isReadOnly) throw FileNotFoundException("Refused by the test")
        val file = when {
            isWrite && isFull -> File("/dev/full")
            !isWrite && isForgetful -> File("/dev/null")
            else -> file(documentId)
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }

    override fun deleteDocument(documentId: String) {
        if (!canDelete) throw UnsupportedOperationException("Refused by the test")
        file(documentId).delete()
    }

    override fun onCreate() = true

    override fun queryRoots(projection: Array<out String>?): Cursor? = null

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor? = null

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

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
