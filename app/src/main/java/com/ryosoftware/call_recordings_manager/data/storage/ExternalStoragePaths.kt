package com.ryosoftware.call_recordings_manager.data.storage

import android.annotation.SuppressLint

/** Authority of Android's shared-storage documents provider (ExternalStorageProvider). */
internal const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

/** Document id of the default recordings directory on the primary shared storage. */
internal const val DEFAULT_DIRECTORY_DOCUMENT_ID = "primary:Recordings/CallRecordings"

/**
 * Turns an ExternalStorageProvider document id (`<volume>:<relative path>`) into a familiar
 * path: `primary:Recordings/CallRecordings` → `/sdcard/Recordings/CallRecordings`,
 * `1A2B-3C4D:Music` → `/storage/1A2B-3C4D/Music`. Returns null if the id has no volume part.
 *
 * The result is only a label for the user; files are never accessed through these paths.
 */
@SuppressLint("SdCardPath")
internal fun externalStorageDisplayPath(documentId: String): String? {
    val separator = documentId.indexOf(':')
    if (separator <= 0) return null
    val volume = documentId.substring(0, separator)
    val relativePath = documentId.substring(separator + 1).trim('/')
    val root = if (volume.equals("primary", ignoreCase = true)) "/sdcard" else "/storage/$volume"
    return if (relativePath.isEmpty()) root else "$root/$relativePath"
}
