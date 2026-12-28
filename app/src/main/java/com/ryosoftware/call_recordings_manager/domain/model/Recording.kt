package com.ryosoftware.call_recordings_manager.domain.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

/**
 * An audio file whose name was successfully interpreted with the configured pattern.
 *
 * @property id stable identifier of the file in its storage (e.g. a SAF document id).
 * @property uri reference to the file, as a string, so the domain stays free of Android types.
 * @property startDateTime start of the *recording* (not of the call), as written in the file name.
 *   Local wall-clock time without zone, exactly as the recorder app wrote it.
 * @property phoneNumber phone number as written in the file name (not normalised).
 * @property audioDuration duration of the audio file; null while unknown or if it cannot be read.
 * @property call the call this recording belongs to, if it could be associated unambiguously.
 * @property contact contact owning [phoneNumber], if known.
 * @property sizeBytes size of the audio file; null if the storage does not report it.
 * @property lastModifiedMillis last modification time of the file (epoch millis); null if the
 *   storage does not report it.
 */
data class Recording(
    val id: String,
    val uri: String,
    val fileName: String,
    val mimeType: String?,
    val startDateTime: LocalDateTime,
    val phoneNumber: String,
    val audioDuration: Duration? = null,
    val call: PhoneCall? = null,
    val contact: ContactInfo? = null,
    val sizeBytes: Long? = null,
    val lastModifiedMillis: Long? = null,
) {
    /** Call direction, derived from the associated call; null when there is no reliable association. */
    val callType: CallType? get() = call?.type

    /**
     * Extension of [fileName] in upper case ("M4A"), which tells users more than the MIME type;
     * null when the name has none. A leading dot marks a hidden file, not an extension.
     */
    val fileType: String?
        get() {
            val dot = fileName.lastIndexOf('.')
            if (dot <= 0 || dot == fileName.lastIndex) return null
            return fileName.substring(dot + 1).uppercase(Locale.ROOT)
        }
}

/**
 * Whether the file was written strictly after [reference]. Without a modification time, the start
 * of the recording, read as local time of [zone], stands for it.
 */
fun Recording.isNewSince(reference: Instant, zone: ZoneId = ZoneId.systemDefault()): Boolean {
    val written = lastModifiedMillis?.let(Instant::ofEpochMilli) ?: startDateTime.atZone(zone).toInstant()
    return written.isAfter(reference)
}
