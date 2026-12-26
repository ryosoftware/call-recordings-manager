package com.ryosoftware.call_recordings_manager.domain.usecase

import com.ryosoftware.call_recordings_manager.domain.repository.RecordingFileRepository
import com.ryosoftware.call_recordings_manager.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Switches to a newly chosen recordings directory: keeps access to it, stores it and then
 * releases the access to the previous one. If access cannot be kept, nothing changes.
 */
class ChangeRecordingDirectoryUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val fileRepository: RecordingFileRepository,
) {

    /** Returns false if the new directory could not be adopted. */
    suspend operator fun invoke(newDirectoryUri: String): Boolean {
        val previous = settingsRepository.settings.first().directoryUri
        if (!fileRepository.persistAccess(newDirectoryUri)) return false

        settingsRepository.setDirectoryUri(newDirectoryUri)
        if (previous != null && previous != newDirectoryUri) {
            fileRepository.releaseAccess(previous)
        }
        return true
    }
}
