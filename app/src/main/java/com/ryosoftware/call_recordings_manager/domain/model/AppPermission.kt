package com.ryosoftware.call_recordings_manager.domain.model

/** Optional runtime permissions. Without them the app keeps working with less information. */
enum class AppPermission(
    /**
     * Whether the permission adds information to the recordings. Only those missing are reported
     * with the recordings and get a notice in the list.
     */
    val enrichesRecordings: Boolean,
) {
    /** Contact name and photo for each number. */
    CONTACTS(enrichesRecordings = true),

    /** Call log: call type (incoming/outgoing) of each recording. */
    CALL_LOG(enrichesRecordings = true),

    /** Calling directly from a recording. */
    CALL_PHONE(enrichesRecordings = false),
}
