package com.ryosoftware.call_recordings_manager.presentation.common

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.ryosoftware.call_recordings_manager.domain.model.Recording

/**
 * Opens the Android Sharesheet to send the recording file (ACTION_SEND).
 *
 * The file is shared through its own storage (SAF) URI, which the app can read; the receiving
 * app gets a temporary read grant only. Returns false if no app can receive it.
 */
fun Context.shareRecording(recording: Recording): Boolean {
    val uri = recording.uri.toUri()
    val send = Intent(Intent.ACTION_SEND)
        .setType(recording.mimeType ?: "audio/*")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The ClipData carries the read grant through the chooser to the chosen app.
    send.clipData = ClipData.newRawUri(recording.fileName, uri)
    return try {
        startActivity(Intent.createChooser(send, null))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
