package com.ryosoftware.call_recordings_manager.domain.model

/** Optional runtime permissions. Without them the app keeps working with less information. */
enum class AppPermission {
    /** Contact name and photo for each number. */
    CONTACTS,

    /** Call log: call type (incoming/outgoing) of each recording. */
    CALL_LOG,
}
