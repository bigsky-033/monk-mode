package com.bigsky033.monkmode.gymlog.data

import android.content.ContentResolver
import android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
import android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

private const val READ_AND_WRITE =
    FLAG_GRANT_READ_URI_PERMISSION or FLAG_GRANT_WRITE_URI_PERMISSION

/** Something in a [BackupFolder]. It is not always a file, because a folder can have any name. */
class InFolder(val address: Uri, val name: String, val isFile: Boolean)

/**
 * The folder that the user has chosen for Automatic Backups, by the [address] from Android's folder picker. The app can
 * delete everything in it, also what is not its own.
 *
 * Any app can be behind the folder. Each function can throw whatever that app throws, and take as long as it likes.
 */
class BackupFolder(private val resolver: ContentResolver, val address: Uri) {
    private val id get() = DocumentsContract.getTreeDocumentId(address)

    /** False when the user or Android has taken the access away, and always on a new phone. */
    val hasAccess: Boolean
        get() = resolver.persistedUriPermissions
            .any { it.uri == address && it.isReadPermission && it.isWritePermission }

    /** Without this, the access ends with the app. Only possible right after the user has chosen the folder. */
    fun keepAccess() = resolver.takePersistableUriPermission(address, READ_AND_WRITE)

    fun giveAccessBack() = resolver.releasePersistableUriPermission(address, READ_AND_WRITE)

    fun name(): String = itself().name

    /** What is in the folder now, but not what is in its folders. Throws when the folder is gone. */
    fun content(): List<InFolder> {
        // Some apps say that a folder is empty when it is gone
        if (itself().isFile) throw IOException("It is not a folder any more")
        return find(DocumentsContract.buildChildDocumentsUriUsingTree(address, id))
    }

    private fun itself() = find(DocumentsContract.buildDocumentUriUsingTree(address, id)).single()

    private fun find(what: Uri): List<InFolder> {
        val columns =
            arrayOf(
                Document.COLUMN_DOCUMENT_ID,
                Document.COLUMN_DISPLAY_NAME,
                Document.COLUMN_MIME_TYPE
            )
        val rows = resolver.query(what, columns, null, null) ?: throw IOException("No answer")
        return rows.use {
            generateSequence { if (rows.moveToNext()) rows else null }.map {
                val type = it.getString(2)
                InFolder(
                    address = DocumentsContract.buildDocumentUriUsingTree(address, it.getString(0)),
                    name = it.getString(1).orEmpty(),
                    isFile = type != null && type != Document.MIME_TYPE_DIR
                )
            }.toList()
        }
    }

    /** Creates an empty file, and returns its address. The app behind the folder can give it another [name]. */
    fun create(name: String): Uri {
        val parent = DocumentsContract.buildDocumentUriUsingTree(address, id)
        return DocumentsContract.createDocument(resolver, parent, "application/json", name)
            ?: throw IOException("Not created")
    }

    /** Fills a new and empty [file]. When this returns, the phone has really stored it. */
    fun write(file: Uri, write: (OutputStream) -> Unit) {
        val stream = resolver.openOutputStream(file) ?: throw IOException("Not opened")
        stream.use {
            write(it)
            it.waitUntilStored()
        }
    }

    fun read(file: Uri): InputStream =
        resolver.openInputStream(file) ?: throw IOException("Not opened")

    fun delete(file: Uri): Boolean = DocumentsContract.deleteDocument(resolver, file)
}
