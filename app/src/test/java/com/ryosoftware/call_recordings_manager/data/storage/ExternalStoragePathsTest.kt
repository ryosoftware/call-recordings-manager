package com.ryosoftware.call_recordings_manager.data.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExternalStoragePathsTest {

    @Test
    fun `primary volume is shown as sdcard`() {
        assertEquals("/sdcard/Recordings/CallRecordings", externalStorageDisplayPath(DEFAULT_DIRECTORY_DOCUMENT_ID))
        assertEquals("/sdcard", externalStorageDisplayPath("primary:"))
    }

    @Test
    fun `other volumes are shown under storage`() {
        assertEquals("/storage/1A2B-3C4D/Music/Calls", externalStorageDisplayPath("1A2B-3C4D:Music/Calls/"))
    }

    @Test
    fun `ids without volume are not described`() {
        assertNull(externalStorageDisplayPath("Recordings"))
        assertNull(externalStorageDisplayPath(":Recordings"))
    }
}
