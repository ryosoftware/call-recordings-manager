package com.ryosoftware.call_recordings_manager.testing

import com.ryosoftware.call_recordings_manager.domain.model.RecordingFile

/** An audio file as listed from storage. */
fun audioFile(name: String, mimeType: String? = "audio/mp4", id: String = name) = RecordingFile(
    id = id,
    uri = "content://tree/document/$id",
    name = name,
    mimeType = mimeType,
    sizeBytes = 1_000,
    lastModifiedMillis = 1_700_000_000_000,
)
