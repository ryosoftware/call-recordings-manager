package com.ryosoftware.call_recordings_manager.domain.model

/**
 * A file found in the recordings directory, before its name is interpreted.
 *
 * @property id identifier of the file within its storage (e.g. SAF document id).
 * @property uri reference to the file, as a string.
 * @property sizeBytes size in bytes, or null if the storage does not report it.
 * @property lastModifiedMillis last modification time (epoch millis), or null if unknown.
 */
data class RecordingFile(
    val id: String,
    val uri: String,
    val name: String,
    val mimeType: String?,
    val sizeBytes: Long?,
    val lastModifiedMillis: Long?,
) {
    val isAudio: Boolean get() = mimeType?.startsWith("audio/") == true
}

/** Result of listing the recordings directory. */
sealed interface FileListing {
    data class Files(val files: List<RecordingFile>) : FileListing

    /** The directory cannot be used (missing or without permission). */
    data class Unavailable(val status: DirectoryStatus) : FileListing

    /** The directory exists and is permitted, but reading it failed. */
    data object ReadError : FileListing
}
