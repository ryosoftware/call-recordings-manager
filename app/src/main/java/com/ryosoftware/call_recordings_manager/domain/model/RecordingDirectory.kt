package com.ryosoftware.call_recordings_manager.domain.model

/** The configured recordings directory and whether it can currently be used. */
data class RecordingDirectory(
    val uri: String,
    /** Human-readable location, e.g. `/sdcard/Recordings/CallRecordings`. */
    val displayPath: String,
    val status: DirectoryStatus,
)

enum class DirectoryStatus {
    ACCESSIBLE,

    /** The directory no longer exists (deleted, moved, storage removed...). */
    NOT_FOUND,

    /** The access permission granted when the directory was chosen is no longer held. */
    NO_PERMISSION,
}
