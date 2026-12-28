package com.ryosoftware.call_recordings_manager.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class RecordingTest {

    private fun recording(fileName: String) = Recording(
        id = "1",
        uri = "content://tree/document/1",
        fileName = fileName,
        mimeType = "audio/mp4",
        startDateTime = LocalDateTime.of(2026, 12, 16, 18, 16, 52),
        phoneNumber = "684523524",
    )

    @Test
    fun `file type is the last extension in upper case`() {
        assertEquals("M4A", recording("CallRecord_20261216-181652_684523524.m4a").fileType)
        assertEquals("AMR", recording("call.backup.Amr").fileType)
    }

    @Test
    fun `file type is unknown without an extension`() {
        assertNull(recording("call").fileType)
        assertNull(recording("call.").fileType)
        assertNull(recording(".m4a").fileType)
    }

    @Test
    fun `a file written after the reference is new`() {
        assertTrue(written(REFERENCE.plusMillis(1)).isNewSince(REFERENCE))
    }

    @Test
    fun `a file written at the reference or before it is not new`() {
        assertFalse(written(REFERENCE).isNewSince(REFERENCE))
        assertFalse(written(REFERENCE.minusMillis(1)).isNewSince(REFERENCE))
    }

    @Test
    fun `without a modification time the start of the recording counts, in the given zone`() {
        // Starts at 18:16:52 local, 17:16:52Z in Madrid.
        val recording = recording("a.m4a")
        val zone = ZoneId.of("Europe/Madrid")

        assertTrue(recording.isNewSince(Instant.parse("2026-12-16T17:16:51Z"), zone))
        assertFalse(recording.isNewSince(Instant.parse("2026-12-16T17:16:52Z"), zone))
    }

    private fun written(at: Instant) = recording("a.m4a").copy(lastModifiedMillis = at.toEpochMilli())

    private companion object {
        val REFERENCE: Instant = Instant.parse("2026-12-20T10:00:00Z")
    }
}
