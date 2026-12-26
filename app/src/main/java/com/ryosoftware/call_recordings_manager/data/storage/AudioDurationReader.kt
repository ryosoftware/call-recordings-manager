package com.ryosoftware.call_recordings_manager.data.storage

import android.content.Context
import android.media.MediaMetadataRetriever
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import com.ryosoftware.call_recordings_manager.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.time.Duration
import javax.inject.Inject

/** Reads the duration stored in an audio file. */
fun interface AudioDurationReader {
    /** Null if the file cannot be opened or its format does not report a duration. */
    suspend fun read(uri: String): Duration?
}

/** [AudioDurationReader] based on MediaMetadataRetriever: reads container metadata, does not decode. */
class MediaMetadataDurationReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AudioDurationReader {

    override suspend fun read(uri: String): Duration? = withContext(ioDispatcher) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri.toUri())
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it >= 0 }
                ?.let(Duration::ofMillis)
        } catch (_: RuntimeException) {
            // IllegalArgumentException / SecurityException / native RuntimeException for
            // missing, unpermitted or unsupported files.
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
