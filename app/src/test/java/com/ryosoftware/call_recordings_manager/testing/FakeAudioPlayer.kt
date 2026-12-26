package com.ryosoftware.call_recordings_manager.testing

import com.ryosoftware.call_recordings_manager.player.AudioPlayer
import com.ryosoftware.call_recordings_manager.player.PlaybackError
import com.ryosoftware.call_recordings_manager.player.PlaybackState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

class FakeAudioPlayer : AudioPlayer {

    private val mutableState = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = mutableState

    val played = mutableListOf<String>()
    var released = false
        private set

    override fun play(id: String, uri: String) {
        played += uri
        mutableState.value = PlaybackState(id = id, isPlaying = true, durationMillis = 3_000)
    }

    override fun pause() = mutableState.update { it.copy(isPlaying = false) }

    override fun resume() = mutableState.update { if (it.id != null) it.copy(isPlaying = true) else it }

    override fun seekTo(positionMillis: Long) = mutableState.update { it.copy(positionMillis = positionMillis) }

    override fun stop() {
        mutableState.value = PlaybackState()
    }

    override fun release() {
        released = true
    }

    fun fail(error: PlaybackError) = mutableState.update { it.copy(isPlaying = false, error = error) }
}
