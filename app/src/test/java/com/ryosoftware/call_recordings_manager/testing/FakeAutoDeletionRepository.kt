package com.ryosoftware.call_recordings_manager.testing

import com.ryosoftware.call_recordings_manager.domain.repository.AutoDeletionRepository

class FakeAutoDeletionRepository : AutoDeletionRepository {

    /** Favorites and commented recordings. */
    val protectedNames = mutableSetOf<String>()

    /** While false, the protected names cannot be read. */
    var readable = true

    /** Runs on each read of the protected names, to change things in the middle of a run. */
    var onReadProtected: () -> Unit = {}

    var count = 0

    override suspend fun protectedFileNames(): Set<String>? {
        onReadProtected()
        return protectedNames.toSet().takeIf { readable }
    }

    override suspend fun deletedCount(): Int = count

    override suspend fun addDeleted(count: Int) {
        this.count += count
    }

    override suspend fun discountDeleted(count: Int) {
        this.count = (this.count - count).coerceAtLeast(0)
    }
}
