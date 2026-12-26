package com.ryosoftware.call_recordings_manager.domain.repository

import com.ryosoftware.call_recordings_manager.domain.model.DeleteResult
import com.ryosoftware.call_recordings_manager.domain.model.FileListing
import com.ryosoftware.call_recordings_manager.domain.model.RecordingDirectory
import kotlinx.coroutines.flow.Flow

/** Access to the storage that holds the recording files, independent of the Android mechanism. */
interface RecordingFileRepository {

    /** Location suggested when the user has not chosen a directory yet. */
    val defaultDirectoryUri: String

    /** Keeps access to [directoryUri] across restarts. Returns false if access cannot be kept. */
    suspend fun persistAccess(directoryUri: String): Boolean

    /** Gives up access previously kept with [persistAccess]. Never fails. */
    suspend fun releaseAccess(directoryUri: String)

    suspend fun inspectDirectory(directoryUri: String): RecordingDirectory

    /** Lists the files directly inside [directoryUri] (not in subdirectories). */
    suspend fun listFiles(directoryUri: String): FileListing

    /**
     * Emits when the content of [directoryUri] may have changed, for as long as it is collected.
     * Nothing is emitted just for starting to collect, and it never fails: if the directory cannot
     * be observed, it stays silent.
     */
    fun directoryChanges(directoryUri: String): Flow<Unit>

    /**
     * Deletes [fileUri], only if it is an audio file obtained from [directoryUri]; anything else
     * is refused with [DeleteResult.NOT_ALLOWED].
     */
    suspend fun deleteFile(directoryUri: String, fileUri: String): DeleteResult
}
