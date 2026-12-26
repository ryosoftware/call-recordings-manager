package com.ryosoftware.call_recordings_manager.testing

import com.ryosoftware.call_recordings_manager.domain.model.RecordingFile
import com.ryosoftware.call_recordings_manager.domain.repository.AudioDurationRepository
import java.time.Duration

class FakeAudioDurationRepository : AudioDurationRepository {

    /** Durations already known, by file id (a null value = known to be unreadable). */
    val known = mutableMapOf<String, Duration?>()

    /** Durations "inside" the audio files, by file id; absent = unreadable. */
    val audio = mutableMapOf<String, Duration>()

    val readIds = mutableListOf<String>()
    var retained: List<String>? = null
        private set

    var saveCalls = 0
        private set

    /** Run on each [read], e.g. to make time pass. */
    var onRead: () -> Unit = {}

    override suspend fun cached(files: List<RecordingFile>): Map<String, Duration?> =
        files.filter { it.id in known }.associate { it.id to known[it.id] }

    override suspend fun read(file: RecordingFile): Duration? {
        readIds += file.id
        onRead()
        return audio[file.id].also { known[file.id] = it }
    }

    override suspend fun save() {
        saveCalls++
    }

    override suspend fun retainOnly(files: List<RecordingFile>) {
        retained = files.map { it.id }
    }
}
