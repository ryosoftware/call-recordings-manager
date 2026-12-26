package com.ryosoftware.call_recordings_manager.domain.matching

/**
 * Decides whether two phone numbers, possibly written in different formats (with or without
 * international prefix, spaces, dashes...), refer to the same line.
 *
 * Implementations must only return true for reliable matches.
 */
fun interface PhoneNumberMatcher {
    fun matches(first: String, second: String): Boolean
}
