package com.ryosoftware.call_recordings_manager.domain.repository

/** Runs the automatic deletion now and then while the app is not open. */
interface AutoDeletionScheduler {

    /** Does nothing if it is already scheduled. */
    fun schedule()

    fun cancel()
}
