package com.ryosoftware.call_recordings_manager.domain.repository

import com.ryosoftware.call_recordings_manager.domain.model.PhoneCall
import java.time.Instant

interface CallLogRepository {

    /**
     * Incoming and outgoing calls (no other call-log types) that started in `[from, to]`.
     * Returns an empty list if the call log cannot be read (no permission).
     */
    suspend fun calls(from: Instant, to: Instant): List<PhoneCall>
}
