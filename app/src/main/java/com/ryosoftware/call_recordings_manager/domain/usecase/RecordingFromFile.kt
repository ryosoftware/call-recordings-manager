package com.ryosoftware.call_recordings_manager.domain.usecase

import com.ryosoftware.call_recordings_manager.domain.model.Recording
import com.ryosoftware.call_recordings_manager.domain.model.RecordingFile
import com.ryosoftware.call_recordings_manager.domain.parser.FileNameParser
import com.ryosoftware.call_recordings_manager.domain.parser.ParseResult

/** The recording held by [file], or null if its name does not match the pattern. */
internal fun FileNameParser.recording(file: RecordingFile): Recording? {
    val result = parse(file.name) as? ParseResult.Success ?: return null
    return Recording(
        id = file.id,
        uri = file.uri,
        fileName = file.name,
        mimeType = file.mimeType,
        startDateTime = result.value.startDateTime,
        phoneNumber = result.value.phoneNumber,
        sizeBytes = file.sizeBytes,
        lastModifiedMillis = file.lastModifiedMillis,
    )
}
