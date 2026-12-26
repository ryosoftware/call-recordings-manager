package com.ryosoftware.call_recordings_manager.domain.model

import java.time.Duration
import java.time.Instant

/**
 * A phone call as recorded in the system call log.
 *
 * Independent of [Recording]: a call may have zero, one or several recordings, and its start
 * time and duration have nothing to do with the start time or duration of any recording.
 *
 * @property startTime when the call started (for Android this is when it started ringing/dialling).
 * @property duration connected (talk) time reported by the call log.
 */
data class PhoneCall(
    val phoneNumber: String,
    val startTime: Instant,
    val duration: Duration,
    val type: CallType,
)
