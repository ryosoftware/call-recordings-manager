package com.ryosoftware.call_recordings_manager.testing

import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.sin

/** Writes a mono 16-bit PCM WAV file with a tone of [durationMillis]. */
fun writeWav(file: File, durationMillis: Int, sampleRate: Int = 8_000): File {
    val samples = sampleRate * durationMillis / 1_000
    val dataSize = samples * 2
    DataOutputStream(FileOutputStream(file).buffered()).use { out ->
        fun int(value: Int) = out.writeInt(Integer.reverseBytes(value))
        fun short(value: Int) = out.writeShort(java.lang.Short.reverseBytes(value.toShort()).toInt())
        out.writeBytes("RIFF"); int(36 + dataSize); out.writeBytes("WAVE")
        out.writeBytes("fmt "); int(16); short(1); short(1); int(sampleRate); int(sampleRate * 2); short(2); short(16)
        out.writeBytes("data"); int(dataSize)
        repeat(samples) { i -> short((sin(2 * PI * 440 * i / sampleRate) * 8_000).toInt()) }
    }
    return file
}
