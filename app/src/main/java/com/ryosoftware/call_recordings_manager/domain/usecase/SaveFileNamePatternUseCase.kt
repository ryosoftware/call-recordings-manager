package com.ryosoftware.call_recordings_manager.domain.usecase

import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.domain.parser.FileNamePatternValidator
import com.ryosoftware.call_recordings_manager.domain.parser.PatternError
import com.ryosoftware.call_recordings_manager.domain.parser.PatternValidationResult
import com.ryosoftware.call_recordings_manager.domain.repository.SettingsRepository
import javax.inject.Inject

sealed interface SavePatternResult {
    data object Saved : SavePatternResult
    data class Rejected(val error: PatternError) : SavePatternResult
}

/** Persists a file-name pattern only if it is valid; an invalid one never replaces the stored one. */
class SaveFileNamePatternUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {

    suspend operator fun invoke(config: FileNamePatternConfig): SavePatternResult =
        when (val validation = FileNamePatternValidator.validate(config)) {
            is PatternValidationResult.Invalid -> SavePatternResult.Rejected(validation.error)
            is PatternValidationResult.Valid -> {
                settingsRepository.setFileNamePattern(config)
                SavePatternResult.Saved
            }
        }
}
