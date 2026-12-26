package com.ryosoftware.call_recordings_manager.domain.usecase

import com.ryosoftware.call_recordings_manager.domain.model.DeleteResult
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import com.ryosoftware.call_recordings_manager.domain.parser.FileNamePatternValidator
import com.ryosoftware.call_recordings_manager.domain.parser.ParseResult
import com.ryosoftware.call_recordings_manager.domain.parser.PatternValidationResult
import com.ryosoftware.call_recordings_manager.domain.repository.RecordingFileRepository
import com.ryosoftware.call_recordings_manager.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Deletes the file of a recording.
 *
 * Only files managed by the app are ever deleted: the file name must still match the configured
 * pattern, and the storage checks that the file is an audio file inside the configured directory.
 */
class DeleteRecordingUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val fileRepository: RecordingFileRepository,
) {

    suspend operator fun invoke(recording: Recording): DeleteResult {
        val settings = settingsRepository.settings.first()
        val directoryUri = settings.directoryUri ?: return DeleteResult.NOT_ALLOWED
        val parser = (FileNamePatternValidator.validate(settings.fileNamePattern) as? PatternValidationResult.Valid)
            ?.parser
            ?: return DeleteResult.NOT_ALLOWED
        if (parser.parse(recording.fileName) !is ParseResult.Success) return DeleteResult.NOT_ALLOWED
        return fileRepository.deleteFile(directoryUri, recording.uri)
    }
}
