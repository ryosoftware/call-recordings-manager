package com.ryosoftware.call_recordings_manager.testing

import com.ryosoftware.call_recordings_manager.domain.model.PhoneCall
import com.ryosoftware.call_recordings_manager.domain.repository.CallLogRepository
import java.time.Instant

class FakeCallLogRepository : CallLogRepository {

    val calls = mutableListOf<PhoneCall>()

    /** Ranges requested, in order. */
    val requests = mutableListOf<Pair<Instant, Instant>>()

    override suspend fun calls(from: Instant, to: Instant): List<PhoneCall> {
        requests += from to to
        return calls.filter { it.startTime in from..to }
    }
}
