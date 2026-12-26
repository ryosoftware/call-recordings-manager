package com.ryosoftware.call_recordings_manager.player

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ryosoftware.call_recordings_manager.testing.writeWav
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Plays real files with ExoPlayer on the device. */
@RunWith(AndroidJUnit4::class)
class Media3AudioPlayerTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private lateinit var player: Media3AudioPlayer
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = File(context.cacheDir, "player-test").apply { mkdirs() }
        instrumentation.runOnMainSync { player = Media3AudioPlayer(context) }
    }

    @After
    fun tearDown() {
        instrumentation.runOnMainSync { player.release() }
        dir.deleteRecursively()
    }

    private fun onMain(block: Media3AudioPlayer.() -> Unit) = instrumentation.runOnMainSync { player.block() }

    private fun awaitState(predicate: (PlaybackState) -> Boolean): PlaybackState =
        runBlocking { withTimeout(10_000) { player.state.first(predicate) } }

    @Test
    fun playsToTheEndReportingDurationAndCanStartAgain() {
        val file = writeWav(File(dir, "tone.wav"), durationMillis = 1_000)

        onMain { play("tone", Uri.fromFile(file).toString()) }
        val playing = awaitState { it.isPlaying }
        assertEquals("tone", playing.id)

        val ended = awaitState { it.hasEnded }
        assertEquals(1_000L, ended.durationMillis)
        assertNull(ended.error)

        onMain { resume() }
        assertTrue(awaitState { it.isPlaying && !it.hasEnded }.isPlaying)
    }

    @Test
    fun pauseSeekAndStop() {
        val file = writeWav(File(dir, "long.wav"), durationMillis = 5_000)
        onMain { play("long", Uri.fromFile(file).toString()) }
        awaitState { it.isPlaying }

        onMain { pause() }
        awaitState { !it.isPlaying }
        onMain { seekTo(3_000) }
        assertEquals(3_000L, awaitState { it.positionMillis >= 3_000 }.positionMillis)

        onMain { stop() }
        assertNull(awaitState { it.id == null }.id)
    }

    @Test
    fun missingFileIsReportedAsNotFound() {
        onMain { play("missing", Uri.fromFile(File(dir, "missing.wav")).toString()) }
        assertEquals(PlaybackError.FILE_NOT_FOUND, awaitState { it.error != null }.error)
    }

    @Test
    fun nonAudioFileIsReportedAsUnsupported() {
        val file = File(dir, "bad.m4a").apply { writeText("not audio data") }
        onMain { play("bad", Uri.fromFile(file).toString()) }
        assertEquals(PlaybackError.UNSUPPORTED_FORMAT, awaitState { it.error != null }.error)
    }
}
