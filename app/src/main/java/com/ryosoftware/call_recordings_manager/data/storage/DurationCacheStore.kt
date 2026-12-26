package com.ryosoftware.call_recordings_manager.data.storage

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * A remembered audio duration. It is only valid while the file keeps the same modification time
 * and size. [durationMillis] is null when the file was read and has no readable duration.
 */
@Serializable
data class CachedDuration(
    val lastModifiedMillis: Long?,
    val sizeBytes: Long?,
    val durationMillis: Long?,
)

/**
 * Persists the duration cache as a JSON file, keyed by file URI. Pure JVM.
 *
 * Reading never fails: a missing, unreadable or corrupt file is treated as an empty cache.
 * Writing goes through a temporary file and a rename, so a crash never leaves a truncated file.
 */
class DurationCacheStore(private val file: File) {

    private val json = Json { ignoreUnknownKeys = true }

    fun load(): Map<String, CachedDuration> = try {
        if (!file.exists()) {
            emptyMap()
        } else {
            json.decodeFromString<CacheFile>(file.readText()).takeIf { it.version == VERSION }?.entries.orEmpty()
        }
    } catch (_: IOException) {
        emptyMap()
    } catch (_: SerializationException) {
        emptyMap()
    } catch (_: IllegalArgumentException) {
        emptyMap()
    }

    fun save(entries: Map<String, CachedDuration>) {
        try {
            file.parentFile?.mkdirs()
            val temporary = File(file.parentFile, "${file.name}.tmp")
            temporary.writeText(json.encodeToString(CacheFile.serializer(), CacheFile(VERSION, entries)))
            Files.move(
                temporary.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: IOException) {
            // The cache is only an optimisation: durations will be read again next time.
        }
    }

    @Serializable
    private data class CacheFile(val version: Int, val entries: Map<String, CachedDuration>)

    private companion object {
        const val VERSION = 1
    }
}
