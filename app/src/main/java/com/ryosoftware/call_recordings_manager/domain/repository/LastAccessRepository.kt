package com.ryosoftware.call_recordings_manager.domain.repository

import kotlinx.coroutines.flow.StateFlow
import java.time.Instant

/** When the user last accessed the app, to tell which recordings are new since then. */
interface LastAccessRepository {

    /**
     * Recordings written after this moment are new: the last time the app was left, or the first
     * time it was opened. Null until the app has been opened and the stored value read. It only
     * changes when the app is opened.
     */
    val newSince: StateFlow<Instant?>

    /** The app has come to the foreground. Harmless to repeat, as after a configuration change. */
    suspend fun onAppOpened()

    /** The app has gone to the background. [newSince] is kept until it is opened again. */
    suspend fun onAppLeft()
}
