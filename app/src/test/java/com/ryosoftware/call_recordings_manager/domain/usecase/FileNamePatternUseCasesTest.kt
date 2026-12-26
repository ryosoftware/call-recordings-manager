package com.ryosoftware.call_recordings_manager.domain.usecase

import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.testing.FakeSettingsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNamePatternUseCasesTest {

    private val default = FileNamePatternConfig.DEFAULT

    @Test
    fun `valid pattern is saved`() = runTest {
        val repository = FakeSettingsRepository()
        val config = default.copy(dateFormat = "uuuuMMdd")

        val result = SaveFileNamePatternUseCase(repository)(config)

        assertEquals(SavePatternResult.Saved, result)
        assertEquals(config, repository.current.fileNamePattern)
    }

    @Test
    fun `invalid pattern does not replace the stored one`() = runTest {
        val repository = FakeSettingsRepository()

        val result = SaveFileNamePatternUseCase(repository)(default.copy(regex = "^(?<date>\\d{8})$"))

        assertTrue(result is SavePatternResult.Rejected)
        assertEquals(default, repository.current.fileNamePattern)
    }
}
