package com.ryosoftware.call_recordings_manager.domain.matching

import com.ryosoftware.call_recordings_manager.domain.model.PhoneCall

/** Outcome of trying to associate one recording with a call. */
sealed interface MatchResult {
    data class Matched(val call: PhoneCall) : MatchResult

    data object NotMatched : MatchResult

    /**
     * Several calls satisfy the criteria. The recording is left without a call (shown without
     * call data); the candidates are kept so the case can be reported.
     */
    data class Ambiguous(val candidates: List<PhoneCall>) : MatchResult
}
