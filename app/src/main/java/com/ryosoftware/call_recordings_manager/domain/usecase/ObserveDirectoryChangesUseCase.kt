package com.ryosoftware.call_recordings_manager.domain.usecase

import com.ryosoftware.call_recordings_manager.domain.repository.RecordingFileRepository
import com.ryosoftware.call_recordings_manager.domain.repository.SettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

/**
 * Emits when the content of the configured directory has changed, following the setting if another
 * directory is chosen. A single recording produces several notifications (created, closed...), so
 * they are reported once they have been quiet for [QUIET_PERIOD].
 */
class ObserveDirectoryChangesUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val fileRepository: RecordingFileRepository,
) {

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    operator fun invoke(): Flow<Unit> = settingsRepository.settings
        .map { it.directoryUri }
        .distinctUntilChanged()
        .flatMapLatest { uri ->
            // Debounced here so that a pending change of a directory no longer used is dropped.
            if (uri == null) emptyFlow() else fileRepository.directoryChanges(uri).debounce(QUIET_PERIOD)
        }

    private companion object {
        val QUIET_PERIOD = 1.seconds
    }
}
