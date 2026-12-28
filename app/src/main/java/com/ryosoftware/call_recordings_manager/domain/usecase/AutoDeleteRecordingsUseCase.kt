package com.ryosoftware.call_recordings_manager.domain.usecase

import com.ryosoftware.call_recordings_manager.domain.model.AppSettings
import com.ryosoftware.call_recordings_manager.domain.model.DeleteResult
import com.ryosoftware.call_recordings_manager.domain.model.FileListing
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import com.ryosoftware.call_recordings_manager.domain.model.ageReference
import com.ryosoftware.call_recordings_manager.domain.model.isOlderThan
import com.ryosoftware.call_recordings_manager.domain.parser.FileNamePatternValidator
import com.ryosoftware.call_recordings_manager.domain.parser.PatternValidationResult
import com.ryosoftware.call_recordings_manager.domain.repository.AutoDeletionRepository
import com.ryosoftware.call_recordings_manager.domain.repository.RecordingFileRepository
import com.ryosoftware.call_recordings_manager.domain.repository.SettingsRepository
import com.ryosoftware.call_recordings_manager.domain.repository.TimeZoneProvider
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** What turning the automatic deletion on would delete now, for any number of days. */
class AutoDeletionPreview(private val references: List<Instant>, private val now: Instant) {
    fun count(days: Int): Int = references.count { isOlderThan(it, days, now) }
}

/**
 * Deletes the recordings older than the age set by the user, leaving favorites, commented ones and
 * those in use. Deletions cannot be undone, so anything that cannot be known for sure means not
 * deleting.
 */
@Singleton
class AutoDeleteRecordingsUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val fileRepository: RecordingFileRepository,
    private val autoDeletionRepository: AutoDeletionRepository,
    private val deleteRecording: DeleteRecordingUseCase,
    private val recordingsInUse: RecordingsInUse,
    private val timeZoneProvider: TimeZoneProvider,
    private val clock: Clock,
) {

    /** A run on entering the app and the background one must not work on the same files. */
    private val mutex = Mutex()

    /** Returns the number of recordings deleted. */
    suspend operator fun invoke(): Int = mutex.withLock { deleteDue() }

    /** Null if it cannot be known: no folder, unreadable, or invalid pattern. */
    suspend fun preview(): AutoDeletionPreview? {
        val candidates = candidates(settingsRepository.settings.first()) ?: return null
        val zone = timeZoneProvider.current()
        return AutoDeletionPreview(candidates.map { it.ageReference(zone) }, clock.instant())
    }

    private suspend fun deleteDue(): Int {
        val settings = settingsRepository.settings.first()
        val days = settings.autoDeleteDays ?: return 0
        val candidates = candidates(settings) ?: return 0
        val zone = timeZoneProvider.current()
        val now = clock.instant()
        val old = candidates
            .map { it to it.ageReference(zone) }
            .filter { (_, reference) -> isOlderThan(reference, days, now) }
            .sortedBy { (_, reference) -> reference }

        var deleted = 0
        for ((recording, _) in old) {
            currentCoroutineContext().ensureActive()
            // All read again for each one: a long run must respect what the user does meanwhile.
            val current = settingsRepository.settings.first()
            if (current.autoDeleteDays != days ||
                current.directoryUri != settings.directoryUri ||
                current.fileNamePattern != settings.fileNamePattern
            ) {
                break
            }
            val protected = autoDeletionRepository.protectedFileNames() ?: break
            if (recording.fileName in protected || recording.id in recordingsInUse) continue

            val result = deleteAndCount(recording)
            if (result == DeleteResult.DELETED) deleted++
            // Every other one would fail the same way.
            if (result == DeleteResult.NO_PERMISSION || result == DeleteResult.NOT_ALLOWED) break
        }
        return deleted
    }

    /** Together and not cancellable, so that no deletion is ever left uncounted. */
    private suspend fun deleteAndCount(recording: Recording): DeleteResult = withContext(NonCancellable) {
        deleteRecording(recording).also { result ->
            if (result == DeleteResult.DELETED) {
                try {
                    autoDeletionRepository.addDeleted(1)
                } catch (_: IOException) {
                    // Only the count of the message is lost.
                }
            }
        }
    }

    /**
     * Recordings of the configured folder that could be deleted if old enough; null if they cannot
     * be known.
     */
    private suspend fun candidates(settings: AppSettings): List<Recording>? {
        val directoryUri = settings.directoryUri ?: return null
        val validation = FileNamePatternValidator.validate(settings.fileNamePattern)
        val parser = (validation as? PatternValidationResult.Valid)?.parser ?: return null
        val listing = fileRepository.listFiles(directoryUri) as? FileListing.Files ?: return null
        val protected = autoDeletionRepository.protectedFileNames() ?: return null
        return listing.files
            .filter { it.isAudio }
            .mapNotNull(parser::recording)
            .filter { it.fileName !in protected && it.id !in recordingsInUse }
    }
}
