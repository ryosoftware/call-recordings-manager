package com.ryosoftware.call_recordings_manager.testing

import com.ryosoftware.call_recordings_manager.domain.model.DeleteResult
import com.ryosoftware.call_recordings_manager.domain.model.DirectoryStatus
import com.ryosoftware.call_recordings_manager.domain.model.FileListing
import com.ryosoftware.call_recordings_manager.domain.model.RecordingDirectory
import com.ryosoftware.call_recordings_manager.domain.repository.RecordingFileRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.onSubscription

class FakeRecordingFileRepository : RecordingFileRepository {

    override val defaultDirectoryUri = "content://default"

    /** URIs whose access the "system" refuses to persist. */
    val refusedUris = mutableSetOf<String>()

    val persistedUris = mutableSetOf<String>()

    /** Status reported for each URI; ACCESSIBLE if absent. */
    val statuses = mutableMapOf<String, DirectoryStatus>()

    override suspend fun persistAccess(directoryUri: String): Boolean {
        if (directoryUri in refusedUris) return false
        persistedUris += directoryUri
        return true
    }

    override suspend fun releaseAccess(directoryUri: String) {
        persistedUris -= directoryUri
    }

    /** Result returned by [listFiles]. */
    var listing: FileListing = FileListing.Files(emptyList())

    var listCalls = 0
        private set

    /** While set and not completed, [listFiles] does not return: a load that is still in progress. */
    var listGate: CompletableDeferred<Unit>? = null

    override suspend fun listFiles(directoryUri: String): FileListing {
        listCalls++
        listGate?.await()
        return listing
    }

    private val changes = mutableMapOf<String, MutableSharedFlow<Unit>>()

    private fun changesOf(directoryUri: String) =
        changes.getOrPut(directoryUri) { MutableSharedFlow(extraBufferCapacity = 64) }

    /** Directories whose observation has been started, in order. */
    val observations = mutableListOf<String>()

    fun isObserved(directoryUri: String) = changesOf(directoryUri).subscriptionCount.value > 0

    /** Reports a change in [directoryUri] to whoever is observing it. */
    fun notifyChange(directoryUri: String) {
        changesOf(directoryUri).tryEmit(Unit)
    }

    override fun directoryChanges(directoryUri: String): Flow<Unit> =
        changesOf(directoryUri).onSubscription { observations += directoryUri }

    /** Result of [deleteFile] for each file URI; DELETED if absent. */
    val deleteResults = mutableMapOf<String, DeleteResult>()

    /** (directoryUri, fileUri) of each delete request. */
    val deleteRequests = mutableListOf<Pair<String, String>>()

    override suspend fun deleteFile(directoryUri: String, fileUri: String): DeleteResult {
        deleteRequests += directoryUri to fileUri
        val result = deleteResults[fileUri] ?: DeleteResult.DELETED
        if (result == DeleteResult.DELETED) {
            (listing as? FileListing.Files)?.let { files -> listing = FileListing.Files(files.files.filter { it.uri != fileUri }) }
        }
        return result
    }

    override suspend fun inspectDirectory(directoryUri: String) = RecordingDirectory(
        uri = directoryUri,
        displayPath = "/path/of/$directoryUri",
        status = statuses[directoryUri] ?: DirectoryStatus.ACCESSIBLE,
    )
}
