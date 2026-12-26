package com.ryosoftware.call_recordings_manager.domain.model

import java.time.Duration
import java.time.LocalDateTime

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
) {
    /** Call direction, derived from the associated call; null when there is no reliable association. */
    val callType: CallType? get() = call?.type
}
