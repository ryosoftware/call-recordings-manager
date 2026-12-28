package com.ryosoftware.call_recordings_manager.domain.usecase

import com.ryosoftware.call_recordings_manager.domain.model.AppSettings
import com.ryosoftware.call_recordings_manager.domain.model.DeleteResult
import com.ryosoftware.call_recordings_manager.domain.model.DirectoryStatus
import com.ryosoftware.call_recordings_manager.domain.model.FileListing
import com.ryosoftware.call_recordings_manager.domain.model.RecordingFile
import com.ryosoftware.call_recordings_manager.testing.FakeAutoDeletionRepository
import com.ryosoftware.call_recordings_manager.testing.FakeRecordingFileRepository
import com.ryosoftware.call_recordings_manager.testing.FakeSettingsRepository
import com.ryosoftware.call_recordings_manager.testing.audioFile
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class AutoDeleteRecordingsUseCaseTest {

    private val settings = FakeSettingsRepository(AppSettings(directoryUri = "content://tree", autoDeleteDays = 30))
    private val files = FakeRecordingFileRepository()
    private val autoDeletion = FakeAutoDeletionRepository()
    private val inUse = RecordingsInUse()

    private val useCase = AutoDeleteRecordingsUseCase(
        settings,
        files,
        autoDeletion,
        DeleteRecordingUseCase(settings, files),
        inUse,
        { ZONE },
        Clock.fixed(NOW, ZoneOffset.UTC),
    )

    /** A file whose name and modification time are those given, as UTC. */
    private fun file(name: String, modified: String? = null): RecordingFile =
        audioFile(name).copy(lastModifiedMillis = modified?.let { Instant.parse(it).toEpochMilli() })

    private fun old(number: Int) = file("CallRecord_20261001-10000${number}_$number.m4a", "2026-10-01T11:00:00Z")

    private fun list(vararg listed: RecordingFile) {
        files.listing = FileListing.Files(listed.toList())
    }

    private val deletedUris get() = files.deleteRequests.map { it.second }

    @Test
    fun `old recordings are deleted, oldest first, and counted`() = runTest {
        val older = file("CallRecord_20260901-100000_1.m4a", "2026-09-01T11:00:00Z")
        val newer = old(2)
        list(newer, older, file("CallRecord_20261220-100000_3.m4a", "2026-12-20T11:00:00Z"))

        assertEquals(2, useCase())

        assertEquals(listOf(older.uri, newer.uri), deletedUris)
        assertEquals(2, autoDeletion.count)
    }

    @Test
    fun `while off nothing is listed or deleted`() = runTest {
        settings.setAutoDeleteDays(null)
        list(old(1))

        assertEquals(0, useCase())

        assertEquals(0, files.listCalls)
        assertTrue(files.deleteRequests.isEmpty())
    }

    @Test
    fun `only what is strictly older than the days set is deleted`() = runTest {
        // Exactly 30 days before now, and a second more.
        val limit = file("CallRecord_20261128-120000_1.m4a", "2026-11-28T12:00:00Z")
        val past = file("CallRecord_20261128-115959_2.m4a", "2026-11-28T11:59:59Z")
        list(limit, past)

        assertEquals(1, useCase())

        assertEquals(listOf(past.uri), deletedUris)
    }

    @Test
    fun `a recent name or a recent file keeps the recording`() = runTest {
        list(
            file("CallRecord_20261220-100000_1.m4a", "2026-01-01T00:00:00Z"),
            file("CallRecord_20260101-100000_2.m4a", "2026-12-20T00:00:00Z"),
        )

        assertEquals(0, useCase())
        assertTrue(files.deleteRequests.isEmpty())
    }

    @Test
    fun `without a modification time the name gives the age`() = runTest {
        val old = file("CallRecord_20261001-100000_1.m4a")
        list(old, file("CallRecord_20261220-100000_2.m4a"))

        assertEquals(1, useCase())

        assertEquals(listOf(old.uri), deletedUris)
    }

    @Test
    fun `protected, in use, non-audio and unparseable files are kept`() = runTest {
        val favorite = old(1)
        val commented = old(2)
        val playing = old(3)
        autoDeletion.protectedNames += listOf(favorite.name, commented.name)
        inUse.hold(this, setOf(playing.id))
        list(
            favorite,
            commented,
            playing,
            old(4).copy(mimeType = "text/plain"),
            file("song.m4a", "2026-01-01T00:00:00Z"),
        )

        assertEquals(0, useCase())
        assertTrue(files.deleteRequests.isEmpty())
    }

    @Test
    fun `nothing is deleted if the protected names cannot be read`() = runTest {
        autoDeletion.readable = false
        list(old(1))

        assertEquals(0, useCase())
        assertTrue(files.deleteRequests.isEmpty())
        assertNull(useCase.preview())
    }

    @Test
    fun `nothing is deleted if the folder cannot be read or the pattern is invalid`() = runTest {
        files.listing = FileListing.ReadError
        assertEquals(0, useCase())
        assertNull(useCase.preview())

        files.listing = FileListing.Unavailable(DirectoryStatus.NO_PERMISSION)
        assertEquals(0, useCase())

        list(old(1))
        settings.setFileNamePattern(settings.current.fileNamePattern.copy(regex = "("))
        settings.setAutoDeleteDays(30)
        assertEquals(0, useCase())
        assertNull(useCase.preview())
        assertTrue(files.deleteRequests.isEmpty())
    }

    @Test
    fun `a recording marked as favorite during the run is respected`() = runTest {
        val first = old(1)
        val second = old(2)
        list(first, second)
        autoDeletion.onReadProtected = {
            if (files.deleteRequests.isNotEmpty()) autoDeletion.protectedNames.add(second.name)
        }

        assertEquals(1, useCase())

        assertEquals(listOf(first.uri), deletedUris)
    }

    @Test
    fun `turning it off during the run stops it`() = runTest {
        list(old(1), old(2), old(3))
        var reads = 0
        autoDeletion.onReadProtected = {
            // The first read is that of the listing; the second, that before the first deletion.
            if (++reads == 2) runBlocking { settings.setAutoDeleteDays(null) }
        }

        assertEquals(1, useCase())
    }

    @Test
    fun `without permission the run stops, other failures are skipped and not counted`() = runTest {
        list(old(1), old(2), old(3))
        files.deleteResults[old(1).uri] = DeleteResult.FAILED
        files.deleteResults[old(2).uri] = DeleteResult.NOT_FOUND

        assertEquals(1, useCase())
        assertEquals(1, autoDeletion.count)

        files.deleteRequests.clear()
        list(old(1), old(2))
        files.deleteResults[old(1).uri] = DeleteResult.NO_PERMISSION

        assertEquals(0, useCase())
        assertEquals(listOf(old(1).uri), deletedUris)
    }

    @Test
    fun `the preview counts what would be deleted for any number of days`() = runTest {
        settings.setAutoDeleteDays(null)
        val favorite = old(3)
        autoDeletion.protectedNames += favorite.name
        list(old(1), file("CallRecord_20261220-100000_2.m4a", "2026-12-20T11:00:00Z"), favorite)

        val preview = useCase.preview()!!

        assertEquals(2, preview.count(1))
        assertEquals(1, preview.count(30))
        assertEquals(0, preview.count(9999))
        assertTrue(files.deleteRequests.isEmpty())
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-12-28T12:00:00Z")
        val ZONE: ZoneId = ZoneOffset.UTC
    }
}
