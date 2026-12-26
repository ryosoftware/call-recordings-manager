package com.ryosoftware.call_recordings_manager.data.storage

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ryosoftware.call_recordings_manager.testing.writeWav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Duration

@RunWith(AndroidJUnit4::class)
class MediaMetadataDurationReaderTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir = File(context.cacheDir, "duration-test").apply { mkdirs() }
    private val reader = MediaMetadataDurationReader(context, Dispatchers.IO)

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun readsTheDurationOfAnAudioFile() = runBlocking {
        val file = writeWav(File(dir, "tone.wav"), durationMillis = 2_500)
        assertEquals(Duration.ofMillis(2_500), reader.read(Uri.fromFile(file).toString()))
    }

    @Test
    fun unreadableFilesHaveNoDuration() = runBlocking {
        val bad = File(dir, "bad.m4a").apply { writeText("not audio data") }
        assertNull(reader.read(Uri.fromFile(bad).toString()))
        assertNull(reader.read(Uri.fromFile(File(dir, "missing.wav")).toString()))
    }
}
