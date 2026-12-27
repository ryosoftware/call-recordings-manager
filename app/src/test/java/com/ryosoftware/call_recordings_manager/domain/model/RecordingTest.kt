package com.ryosoftware.call_recordings_manager.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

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
}
