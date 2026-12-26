package com.ryosoftware.call_recordings_manager.data.storage

import android.provider.DocumentsContract
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ryosoftware.call_recordings_manager.domain.model.DeleteResult
import com.ryosoftware.call_recordings_manager.domain.model.DirectoryStatus
import com.ryosoftware.call_recordings_manager.domain.model.FileListing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Storage access through the real Android providers. Granting a directory needs the system
 * picker, so these tests cover the behaviour without access and the deletion safeguards.
 */
@RunWith(AndroidJUnit4::class)
class SafRecordingFileRepositoryTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val repository = SafRecordingFileRepository(context, Dispatchers.IO)

    // A directory the app never has access to, so the result does not depend on grants made
    // while using the app on the same device.
    private val treeId = "primary:Recordings/NotGrantedInTests"
    private val treeUri = DocumentsContract.buildTreeDocumentUri(EXTERNAL_STORAGE_AUTHORITY, treeId).toString()

    private fun documentInTree(tree: String, documentId: String) = DocumentsContract.buildDocumentUriUsingTree(
        DocumentsContract.buildTreeDocumentUri(EXTERNAL_STORAGE_AUTHORITY, tree),
        documentId,
    ).toString()

    @Test
    fun directoryWithoutGrantedAccessIsReportedAsSuch() = runBlocking {
        assertEquals(FileListing.Unavailable(DirectoryStatus.NO_PERMISSION), repository.listFiles(treeUri))
        assertEquals(DirectoryStatus.NO_PERMISSION, repository.inspectDirectory(treeUri).status)
        assertEquals("/sdcard/Recordings/NotGrantedInTests", repository.inspectDirectory(treeUri).displayPath)
    }

    @Test
    fun observingWithoutGrantedAccessStaysSilent() = runBlocking {
        assertNull(withTimeoutOrNull(2_000) { repository.directoryChanges(treeUri).first() })
    }

    @Test
    fun filesOutsideTheConfiguredDirectoryAreNeverDeleted() = runBlocking {
        val otherTree = documentInTree("primary:Download", "primary:Download/CallRecord_20261216-181652_1.m4a")
        val plainDocument = DocumentsContract.buildDocumentUri(
            EXTERNAL_STORAGE_AUTHORITY,
            "$treeId/CallRecord_20261216-181652_1.m4a",
        ).toString()
        val otherProvider = "content://media/external/audio/media/1"

        for (uri in listOf(otherTree, plainDocument, otherProvider)) {
            assertEquals(uri, DeleteResult.NOT_ALLOWED, repository.deleteFile(treeUri, uri))
        }
    }

    @Test
    fun deletingWithoutAccessReportsNoPermission() = runBlocking {
        val file = documentInTree(treeId, "$treeId/CallRecord_20261216-181652_1.m4a")
        assertEquals(DeleteResult.NO_PERMISSION, repository.deleteFile(treeUri, file))
    }
}
