package com.ryosoftware.call_recordings_manager.player

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * [AudioPlayer] backed by Media3 ExoPlayer. Must be used from the main thread.
 *
 * Handles audio focus (pauses when another app or a call takes the audio) and pauses when the
 * headphones are disconnected.
 */
class Media3AudioPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
) : AudioPlayer {

    private val player: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(),
            /* handleAudioFocus = */ true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var progressJob: Job? = null
    private var currentUri: Uri? = null

    private val mutableState = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = mutableState.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish()

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) startProgressUpdates() else progressJob?.cancel()
        }

        override fun onPlayerError(error: PlaybackException) {
            val playbackError = error.toPlaybackError()
            mutableState.update { it.copy(isPlaying = false, error = playbackError) }
            if (playbackError == PlaybackError.OTHER) checkFileStillExists()
        }
    }

    init {
        player.addListener(listener)
    }

    override fun play(id: String, uri: String) {
        mutableState.value = PlaybackState(id = id)
        currentUri = uri.toUri()
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()
    }

    override fun pause() = player.pause()

    override fun resume() {
        val current = mutableState.value
        if (current.id == null || current.error != null) return
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        player.play()
    }

    override fun seekTo(positionMillis: Long) {
        player.seekTo(positionMillis.coerceAtLeast(0))
        publish()
    }

    override fun stop() {
        player.stop()
        player.clearMediaItems()
        currentUri = null
        mutableState.value = PlaybackState()
    }

    override fun release() {
        scope.cancel()
        player.removeListener(listener)
        player.release()
    }

    private fun publish() {
        val current = mutableState.value
        if (current.id == null) return
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it >= 0 }
        mutableState.value = current.copy(
            isPlaying = player.isPlaying,
            positionMillis = player.currentPosition.coerceAtLeast(0),
            durationMillis = duration ?: current.durationMillis,
            hasEnded = player.playbackState == Player.STATE_ENDED,
        )
    }

    /**
     * Some storage providers report a deleted file as a generic error: if the file can no longer
     * be found, report it as such.
     */
    private fun checkFileStillExists() {
        val uri = currentUri ?: return
        scope.launch {
            val exists = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.query(uri, null, null, null, null)?.use { it.moveToFirst() } == true
                } catch (_: Exception) {
                    // Providers throw various exceptions for missing documents.
                    false
                }
            }
            if (!exists && currentUri == uri) {
                mutableState.update { it.copy(error = PlaybackError.FILE_NOT_FOUND) }
            }
        }
    }

    /** The player does not report position changes; poll them while playing. */
    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                publish()
                delay(PROGRESS_INTERVAL_MILLIS)
            }
        }
    }

    private fun PlaybackException.toPlaybackError(): PlaybackError = when (errorCode) {
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> PlaybackError.FILE_NOT_FOUND
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> PlaybackError.NO_PERMISSION
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
        -> PlaybackError.UNSUPPORTED_FORMAT
        else -> PlaybackError.OTHER
    }

    private companion object {
        const val PROGRESS_INTERVAL_MILLIS = 250L
    }
}
