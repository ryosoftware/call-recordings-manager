package com.ryosoftware.call_recordings_manager.domain.model

/** Outcome of deleting a recording file. */
enum class DeleteResult {
    DELETED,

    /** The file did not exist any more. */
    NOT_FOUND,

    /** Access to the directory was lost. */
    NO_PERMISSION,

    /** The file is not a recording of the configured directory: it is never deleted. */
    NOT_ALLOWED,

    /** The storage refused or failed to delete it. */
    FAILED,
}
