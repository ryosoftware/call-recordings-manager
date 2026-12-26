package com.ryosoftware.call_recordings_manager.data.storage

import com.ryosoftware.call_recordings_manager.di.IoDispatcher
import com.ryosoftware.call_recordings_manager.domain.model.RecordingFile
import com.ryosoftware.call_recordings_manager.domain.repository.AudioDurationRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [AudioDurationRepository] that keeps durations in memory and in a JSON file
 * ([DurationCacheStore]). An entry is valid while the file keeps its modification time and size.
 */
@Singleton
class CachedAudioDurationRepository @Inject constructor(
    private val store: DurationCacheStore,
    private val reader: AudioDurationReader,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AudioDurationRepository {

    private val mutex = Mutex()
    private var entries: MutableMap<String, CachedDuration>? = null
    private var dirty = false

    /** Must be called with [mutex] held. Loads the file the first time. */
    private suspend fun memory(): MutableMap<String, CachedDuration> =
        entries ?: withContext(ioDispatcher) { store.load().toMutableMap() }.also { entries = it }

    override suspend fun cached(files: List<RecordingFile>): Map<String, Duration?> = mutex.withLock {
        val memory = memory()
        buildMap {
            for (file in files) {
                val entry = memory[file.uri] ?: continue
                if (entry.lastModifiedMillis == file.lastModifiedMillis && entry.sizeBytes == file.sizeBytes) {
                    put(file.id, entry.durationMillis?.let(Duration::ofMillis))
                }
            }
        }
    }

    override suspend fun read(file: RecordingFile): Duration? {
        val duration = reader.read(file.uri)
        mutex.withLock {
            memory()[file.uri] = CachedDuration(file.lastModifiedMillis, file.sizeBytes, duration?.toMillis())
            dirty = true
        }
        return duration
    }

    override suspend fun save() = mutex.withLock {
        if (!dirty) return@withLock
        val snapshot = HashMap(memory())
        withContext(ioDispatcher) { store.save(snapshot) }
        dirty = false
    }

    override suspend fun retainOnly(files: List<RecordingFile>) {
        mutex.withLock {
            val keep = files.mapTo(HashSet()) { it.uri }
            if (memory().keys.retainAll(keep)) dirty = true
        }
        save()
    }
}
