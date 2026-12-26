package com.ryosoftware.call_recordings_manager.player

import kotlinx.coroutines.flow.StateFlow

/**
 * Plays one audio file at a time, in the foreground only (no background service).
 * Pure Kotlin contract, so that ViewModels can be tested with a fake.
 */
interface AudioPlayer {

    val state: StateFlow<PlaybackState>

    /** Loads [uri] (identified by [id]) and starts playing it from the beginning. */
    fun play(id: String, uri: String)

    fun pause()

    /** Resumes the loaded file; from the beginning if it had ended. */
    fun resume()

    fun seekTo(positionMillis: Long)

    /** Stops and unloads the current file. */
    fun stop()

    /** Frees the player; it cannot be used afterwards. */
    fun release()
}

data class PlaybackState(
    /** Id of the loaded file, or null when nothing is loaded. */
    val id: String? = null,
    val isPlaying: Boolean = false,
    val positionMillis: Long = 0,
    /** Total duration, once known. */
    val durationMillis: Long? = null,
    val hasEnded: Boolean = false,
    val error: PlaybackError? = null,
)

enum class PlaybackError {
    /** The file no longer exists. */
    FILE_NOT_FOUND,

    /** Access to the file was lost. */
    NO_PERMISSION,

    /** The audio format or codec cannot be played on this device. */
    UNSUPPORTED_FORMAT,

    /** Any other read or playback failure. */
    OTHER,
}
