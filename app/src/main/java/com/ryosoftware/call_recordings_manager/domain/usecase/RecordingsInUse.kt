package com.ryosoftware.call_recordings_manager.domain.usecase

import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Recordings that must not be deleted under the user, such as the one in the player. Kept by the
 * screens, read by the automatic deletion from other threads.
 */
@Singleton
class RecordingsInUse @Inject constructor() {

    /** Per owner, so that one that goes away does not release what another still holds. */
    private val held = ConcurrentHashMap<Any, Set<String>>()

    /** Replaces the ids of the recordings that [owner] is using; none to release them all. */
    fun hold(owner: Any, ids: Set<String>) {
        if (ids.isEmpty()) held.remove(owner) else held[owner] = ids
    }

    operator fun contains(id: String): Boolean = held.values.any { id in it }
}
