package com.ryosoftware.call_recordings_manager.domain.repository

/** What the automatic deletion needs to remember and to respect. */
interface AutoDeletionRepository {

    /**
     * File names of the recordings that are never deleted automatically: favorites and those with a
     * comment. Null if they cannot be read, which is not the same as there being none: nothing must
     * be deleted then.
     */
    suspend fun protectedFileNames(): Set<String>?

    /** Recordings deleted automatically that the user has not been told about; 0 if unreadable. */
    suspend fun deletedCount(): Int

    suspend fun addDeleted(count: Int)

    /**
     * Takes [count] off, once the user has been told. Subtracted rather than cleared, so that what
     * is deleted while the message is on screen is not lost.
     */
    suspend fun discountDeleted(count: Int)
}
