package com.ryosoftware.call_recordings_manager.data.storage

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import com.ryosoftware.call_recordings_manager.di.IoDispatcher
import com.ryosoftware.call_recordings_manager.domain.model.DeleteResult
import com.ryosoftware.call_recordings_manager.domain.model.DirectoryStatus
import com.ryosoftware.call_recordings_manager.domain.model.FileListing
import com.ryosoftware.call_recordings_manager.domain.model.RecordingDirectory
import com.ryosoftware.call_recordings_manager.domain.model.RecordingFile
import com.ryosoftware.call_recordings_manager.domain.repository.RecordingFileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import javax.inject.Inject

/**
 * [RecordingFileRepository] based on the Storage Access Framework.
 *
 * The directory is a tree URI obtained from ACTION_OPEN_DOCUMENT_TREE; access survives restarts
 * through persistable URI permissions. No broad storage permission is needed.
 */
class SafRecordingFileRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : RecordingFileRepository {

    private val resolver: ContentResolver get() = context.contentResolver

    override val defaultDirectoryUri: String =
        DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, DEFAULT_DIRECTORY_DOCUMENT_ID).toString()

    override suspend fun persistAccess(directoryUri: String): Boolean = withContext(ioDispatcher) {
        try {
            // Write access is needed to delete recordings.
            resolver.takePersistableUriPermission(directoryUri.toUri(), ACCESS_FLAGS)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override suspend fun releaseAccess(directoryUri: String) = withContext(ioDispatcher) {
        try {
            resolver.releasePersistableUriPermission(directoryUri.toUri(), ACCESS_FLAGS)
        } catch (_: SecurityException) {
            // Not held (already revoked): nothing to release.
        }
    }

    override suspend fun inspectDirectory(directoryUri: String): RecordingDirectory =
        withContext(ioDispatcher) {
            val treeUri = directoryUri.toUri()
            RecordingDirectory(
                uri = directoryUri,
                displayPath = displayPath(treeUri),
                status = status(treeUri),
            )
        }

    override suspend fun listFiles(directoryUri: String): FileListing = withContext(ioDispatcher) {
        val treeUri = directoryUri.toUri()
        val status = status(treeUri)
        if (status != DirectoryStatus.ACCESSIBLE) return@withContext FileListing.Unavailable(status)

        try {
            // A single query returns every child with the needed columns; much faster than
            // DocumentFile.listFiles(), which queries each file separately.
            resolver.query(childrenUri(treeUri), CHILD_PROJECTION, null, null, null)?.use { cursor ->
                val files = ArrayList<RecordingFile>(cursor.count)
                while (cursor.moveToNext()) {
                    val mimeType = cursor.getStringOrNull(COLUMN_MIME)
                    if (mimeType == Document.MIME_TYPE_DIR) continue
                    val documentId = cursor.getStringOrNull(COLUMN_ID) ?: continue
                    files += RecordingFile(
                        id = documentId,
                        uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId).toString(),
                        name = cursor.getStringOrNull(COLUMN_NAME) ?: continue,
                        mimeType = mimeType,
                        sizeBytes = cursor.getLongOrNull(COLUMN_SIZE),
                        lastModifiedMillis = cursor.getLongOrNull(COLUMN_LAST_MODIFIED),
                    )
                }
                FileListing.Files(files)
            } ?: FileListing.ReadError
        } catch (_: SecurityException) {
            FileListing.Unavailable(DirectoryStatus.NO_PERMISSION)
        } catch (_: FileNotFoundException) {
            FileListing.Unavailable(DirectoryStatus.NOT_FOUND)
        } catch (_: IllegalArgumentException) {
            FileListing.Unavailable(DirectoryStatus.NOT_FOUND)
        } catch (_: RuntimeException) {
            // Provider-side failures (e.g. IllegalStateException, remote exceptions).
            FileListing.ReadError
        }
    }

    override fun directoryChanges(directoryUri: String): Flow<Unit> = callbackFlow {
        // No handler: notified on the caller's (binder) thread, without involving the main one.
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        var cursor: Cursor? = null
        try {
            // The cursor stays open while collected: the external storage provider only watches a
            // directory while one is open on it. It is observed through the cursor because the URI
            // the provider notifies is the cursor's own, which may not be the queried tree URI.
            cursor = resolver.query(
                childrenUri(directoryUri.toUri()),
                arrayOf(Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null,
            )
            cursor?.registerContentObserver(observer)
        } catch (e: CancellationException) {
            throw e
        } catch (_: FileNotFoundException) {
            // Cannot be observed: stay silent. Reloading by hand or on resume still works.
        } catch (_: RuntimeException) {
            // Same: no access, unknown directory or provider failure.
        }
        // Also runs if the collection was cancelled while the query was in progress.
        awaitClose {
            cursor?.let {
                // Throws if the registration above failed.
                runCatching { it.unregisterContentObserver(observer) }
                it.close()
            }
        }
    }.conflate().flowOn(ioDispatcher)

    override suspend fun deleteFile(directoryUri: String, fileUri: String): DeleteResult =
        withContext(ioDispatcher) {
            val treeUri = directoryUri.toUri()
            val documentUri = fileUri.toUri()
            try {
                if (!isInTree(treeUri, documentUri)) return@withContext DeleteResult.NOT_ALLOWED
                val mimeType = documentMimeType(documentUri) ?: return@withContext DeleteResult.NOT_FOUND
                if (!mimeType.startsWith("audio/")) return@withContext DeleteResult.NOT_ALLOWED

                if (DocumentsContract.deleteDocument(resolver, documentUri)) DeleteResult.DELETED else DeleteResult.FAILED
            } catch (_: SecurityException) {
                DeleteResult.NO_PERMISSION
            } catch (_: FileNotFoundException) {
                DeleteResult.NOT_FOUND
            } catch (_: IllegalArgumentException) {
                // Some providers report a missing document this way (seen with external storage).
                if (exists(documentUri)) DeleteResult.FAILED else DeleteResult.NOT_FOUND
            } catch (_: RuntimeException) {
                DeleteResult.FAILED
            }
        }

    private fun childrenUri(treeUri: Uri): Uri =
        DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))

    /** The document was obtained through the same directory tree (and provider) as [treeUri]. */
    private fun isInTree(treeUri: Uri, documentUri: Uri): Boolean =
        documentUri.authority == treeUri.authority &&
            DocumentsContract.isTreeUri(documentUri) &&
            DocumentsContract.getTreeDocumentId(documentUri) == DocumentsContract.getTreeDocumentId(treeUri)

    /**
     * MIME type of the document, or null if it does not exist.
     * Throws [SecurityException] without access, like any other query.
     */
    private fun documentMimeType(documentUri: Uri): String? =
        resolver.query(documentUri, arrayOf(Document.COLUMN_MIME_TYPE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else null
        }

    private fun exists(documentUri: Uri): Boolean = try {
        documentMimeType(documentUri) != null
    } catch (_: Exception) {
        // Providers throw various exceptions for missing documents.
        false
    }

    private fun Cursor.getStringOrNull(index: Int): String? = if (isNull(index)) null else getString(index)

    private fun Cursor.getLongOrNull(index: Int): Long? = if (isNull(index)) null else getLong(index)

    private fun status(treeUri: Uri): DirectoryStatus {
        val permitted = resolver.persistedUriPermissions.any { it.uri == treeUri && it.isReadPermission }
        if (!permitted) return DirectoryStatus.NO_PERMISSION

        return try {
            val documentUri = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri),
            )
            resolver.query(documentUri, arrayOf(Document.COLUMN_MIME_TYPE), null, null, null)?.use { cursor ->
                val isDirectory = cursor.moveToFirst() && cursor.getString(0) == Document.MIME_TYPE_DIR
                if (isDirectory) DirectoryStatus.ACCESSIBLE else DirectoryStatus.NOT_FOUND
            } ?: DirectoryStatus.NOT_FOUND
        } catch (_: SecurityException) {
            DirectoryStatus.NO_PERMISSION
        } catch (_: FileNotFoundException) {
            DirectoryStatus.NOT_FOUND
        } catch (_: IllegalArgumentException) {
            // Not a tree URI, or the provider rejects the document id (e.g. volume removed).
            DirectoryStatus.NOT_FOUND
        } catch (_: IllegalStateException) {
            DirectoryStatus.NOT_FOUND
        }
    }

    private fun displayPath(treeUri: Uri): String {
        val documentId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: IllegalArgumentException) {
            return treeUri.toString()
        }
        if (treeUri.authority == EXTERNAL_STORAGE_AUTHORITY) {
            externalStorageDisplayPath(documentId)?.let { return it }
        }
        return queryDisplayName(treeUri, documentId) ?: documentId
    }

    private fun queryDisplayName(treeUri: Uri, documentId: String): String? = try {
        val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
        resolver.query(documentUri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: Exception) {
        // Best effort: the caller falls back to the document id.
        null
    }

    private companion object {
        const val ACCESS_FLAGS =
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        val CHILD_PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
        )
        const val COLUMN_ID = 0
        const val COLUMN_NAME = 1
        const val COLUMN_MIME = 2
        const val COLUMN_SIZE = 3
        const val COLUMN_LAST_MODIFIED = 4
    }
}
