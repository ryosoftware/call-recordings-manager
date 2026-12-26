package com.ryosoftware.call_recordings_manager.domain.usecase

import com.ryosoftware.call_recordings_manager.domain.model.AppSettings
import com.ryosoftware.call_recordings_manager.testing.FakeRecordingFileRepository
import com.ryosoftware.call_recordings_manager.testing.FakeSettingsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangeRecordingDirectoryUseCaseTest {

    private val files = FakeRecordingFileRepository()

    @Test
    fun `first directory is persisted and stored`() = runTest {
        val settings = FakeSettingsRepository()

        assertTrue(ChangeRecordingDirectoryUseCase(settings, files)("content://new"))

        assertEquals("content://new", settings.current.directoryUri)
        assertEquals(setOf("content://new"), files.persistedUris)
    }

    @Test
    fun `changing directory releases the previous access`() = runTest {
        val settings = FakeSettingsRepository(AppSettings(directoryUri = "content://old"))
        files.persistedUris += "content://old"

        assertTrue(ChangeRecordingDirectoryUseCase(settings, files)("content://new"))

        assertEquals("content://new", settings.current.directoryUri)
        assertEquals(setOf("content://new"), files.persistedUris)
    }

    @Test
    fun `choosing the same directory again keeps its access`() = runTest {
        val settings = FakeSettingsRepository(AppSettings(directoryUri = "content://same"))

        assertTrue(ChangeRecordingDirectoryUseCase(settings, files)("content://same"))

        assertEquals(setOf("content://same"), files.persistedUris)
    }

    @Test
    fun `if access cannot be kept nothing changes`() = runTest {
        val settings = FakeSettingsRepository(AppSettings(directoryUri = "content://old"))
        files.persistedUris += "content://old"
        files.refusedUris += "content://new"

        assertFalse(ChangeRecordingDirectoryUseCase(settings, files)("content://new"))

        assertEquals("content://old", settings.current.directoryUri)
        assertEquals(setOf("content://old"), files.persistedUris)
    }
}
