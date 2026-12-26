package com.ryosoftware.call_recordings_manager.domain.repository

import com.ryosoftware.call_recordings_manager.domain.model.RecordingFile
import java.time.Duration

/**
 * Durations of audio files. Reading a duration is slow, so implementations keep known values
 * and only read files that are new or have changed.
 */
interface AudioDurationRepository {

    /**
     * Durations already known for [files], keyed by [RecordingFile.id], without reading audio.
     * A key with a null value means the file was read before and its duration is not readable.
     * Files that are not keys still have to be read with [read].
     */
    suspend fun cached(files: List<RecordingFile>): Map<String, Duration?>

    /** Reads the duration from the audio itself and remembers it. Null if it cannot be read. */
    suspend fun read(file: RecordingFile): Duration?

    /** Persists what has been read so far. */
    suspend fun save()

    /** Forgets every file not in [files] and persists. */
    suspend fun retainOnly(files: List<RecordingFile>)
}
