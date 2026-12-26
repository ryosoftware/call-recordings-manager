package com.ryosoftware.call_recordings_manager.data.storage

import com.ryosoftware.call_recordings_manager.testing.audioFile
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Duration

class DurationCacheTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val cacheFile get() = File(folder.root, "durations.json")

    @Test
    fun `store round trip`() {
        val entries = mapOf(
            "content://a" to CachedDuration(1L, 2L, 3_000L),
            "content://b" to CachedDuration(null, null, null),
        )
        DurationCacheStore(cacheFile).save(entries)

        assertEquals(entries, DurationCacheStore(cacheFile).load())
    }

    @Test
    fun `missing or corrupt file is an empty cache`() {
        assertTrue(DurationCacheStore(cacheFile).load().isEmpty())

        cacheFile.writeText("{ not json")
        assertTrue(DurationCacheStore(cacheFile).load().isEmpty())
    }

    @Test
    fun `durations are read once and survive a restart`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val reads = mutableListOf<String>()
        val reader = AudioDurationReader { uri -> reads += uri; Duration.ofSeconds(42) }
        val file = audioFile("a.m4a")

        val repository = CachedAudioDurationRepository(DurationCacheStore(cacheFile), reader, dispatcher)
        assertTrue(repository.cached(listOf(file)).isEmpty())
        assertEquals(Duration.ofSeconds(42), repository.read(file))
        repository.save()

        val restarted = CachedAudioDurationRepository(DurationCacheStore(cacheFile), reader, dispatcher)
        assertEquals(mapOf(file.id to Duration.ofSeconds(42)), restarted.cached(listOf(file)))
        assertEquals(listOf(file.uri), reads)
    }

    @Test
    fun `entry is invalid when the file changes`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repository = CachedAudioDurationRepository(
            DurationCacheStore(cacheFile),
            { Duration.ofSeconds(1) },
            dispatcher,
        )
        val file = audioFile("a.m4a")
        repository.read(file)

        assertTrue(repository.cached(listOf(file.copy(sizeBytes = 2_000))).isEmpty())
        assertTrue(repository.cached(listOf(file.copy(lastModifiedMillis = 1L))).isEmpty())
    }

    @Test
    fun `unreadable files are remembered as unreadable`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repository = CachedAudioDurationRepository(DurationCacheStore(cacheFile), { null }, dispatcher)
        val file = audioFile("broken.m4a")

        repository.read(file)

        val cached = repository.cached(listOf(file))
        assertTrue(file.id in cached)
        assertEquals(null, cached[file.id])
    }

    @Test
    fun `durations of a load cancelled before saving are written by the next one`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repository = CachedAudioDurationRepository(
            DurationCacheStore(cacheFile),
            { Duration.ofSeconds(1) },
            dispatcher,
        )
        val file = audioFile("a.m4a")
        repository.read(file) // the load is cancelled here: no save

        // The next load has nothing left to read or to forget.
        repository.retainOnly(listOf(file))

        assertEquals(setOf(file.uri), DurationCacheStore(cacheFile).load().keys)
    }

    @Test
    fun `retain forgets other files and persists`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repository = CachedAudioDurationRepository(
            DurationCacheStore(cacheFile),
            { Duration.ofSeconds(1) },
            dispatcher,
        )
        val kept = audioFile("kept.m4a")
        val deleted = audioFile("deleted.m4a")
        repository.read(kept)
        repository.read(deleted)

        repository.retainOnly(listOf(kept))

        assertEquals(setOf(kept.uri), DurationCacheStore(cacheFile).load().keys)
    }
}
