package com.ryosoftware.call_recordings_manager.domain.usecase

import com.ryosoftware.call_recordings_manager.domain.model.AppSettings
import com.ryosoftware.call_recordings_manager.domain.model.DeleteResult
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import com.ryosoftware.call_recordings_manager.testing.FakeRecordingFileRepository
import com.ryosoftware.call_recordings_manager.testing.FakeSettingsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class DeleteRecordingUseCaseTest {

    private val files = FakeRecordingFileRepository()

    private fun recording(fileName: String = "CallRecord_20261216-181652_684523524.m4a") = Recording(
        id = fileName,
        uri = "content://tree/document/$fileName",
        fileName = fileName,
        mimeType = "audio/mp4",
        startDateTime = LocalDateTime.of(2026, 12, 16, 18, 16, 52),
        phoneNumber = "684523524",
    )

    @Test
    fun `a recording of the configured directory is deleted there`() = runTest {
        val useCase = DeleteRecordingUseCase(FakeSettingsRepository(AppSettings(directoryUri = "content://tree")), files)

        assertEquals(DeleteResult.DELETED, useCase(recording()))
        assertEquals(listOf("content://tree" to recording().uri), files.deleteRequests)
    }

    @Test
    fun `storage results are passed on`() = runTest {
        val useCase = DeleteRecordingUseCase(FakeSettingsRepository(AppSettings(directoryUri = "content://tree")), files)
        files.deleteResults[recording().uri] = DeleteResult.NO_PERMISSION

        assertEquals(DeleteResult.NO_PERMISSION, useCase(recording()))
    }

    @Test
    fun `nothing is deleted without directory or when the name no longer matches the pattern`() = runTest {
        assertEquals(DeleteResult.NOT_ALLOWED, DeleteRecordingUseCase(FakeSettingsRepository(), files)(recording()))

        val otherPattern = FileNamePatternConfig.DEFAULT.copy(regex = """^Other_(?<date>\d{8})-(?<time>\d{6})_(?<phone>.+)$""")
        val settings = FakeSettingsRepository(AppSettings(directoryUri = "content://tree", fileNamePattern = otherPattern))
        assertEquals(DeleteResult.NOT_ALLOWED, DeleteRecordingUseCase(settings, files)(recording()))

        assertTrue(files.deleteRequests.isEmpty())
    }
}
