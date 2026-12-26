package com.ryosoftware.call_recordings_manager.data.phone

import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.PhoneNumberUtil.MatchType
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber
import com.ryosoftware.call_recordings_manager.domain.matching.PhoneNumberMatcher

/**
 * [PhoneNumberMatcher] backed by libphonenumber. Pure JVM, so it can be unit-tested.
 *
 * 1. Both numbers are parsed with the default region (numbers without international prefix are
 *    taken as national numbers of that region). Same full number → match.
 * 2. Otherwise libphonenumber compares the raw strings: if one of them has no country code and the
 *    national numbers are identical (`NSN_MATCH`), it is a match. This covers a wrong or unknown
 *    default region. `SHORT_NSN_MATCH` (one number is only a suffix of the other) is not reliable
 *    and is rejected.
 * 3. If a number cannot be parsed at all, only an exact match of its digits is accepted.
 *
 * @param defaultRegion supplies the ISO 3166-1 alpha-2 region (e.g. "ES"); evaluated on each call
 *   so that a SIM change is picked up.
 */
class LibPhoneNumberMatcher(
    private val defaultRegion: () -> String,
    private val util: PhoneNumberUtil = PhoneNumberUtil.getInstance(),
) : PhoneNumberMatcher {

    override fun matches(first: String, second: String): Boolean {
        if (first.isBlank() || second.isBlank()) return false

        val region = defaultRegion().uppercase()
        val firstNumber = parseOrNull(first, region)
        val secondNumber = parseOrNull(second, region)

        if (firstNumber != null && secondNumber != null) {
            if (util.isNumberMatch(firstNumber, secondNumber) == MatchType.EXACT_MATCH) return true
            return when (util.isNumberMatch(first, second)) {
                MatchType.EXACT_MATCH, MatchType.NSN_MATCH -> true
                else -> false
            }
        }

        val firstDigits = first.digitsOnly()
        return firstDigits.isNotEmpty() && firstDigits == second.digitsOnly()
    }

    private fun parseOrNull(number: String, region: String): PhoneNumber? =
        try {
            util.parse(number, region)
        } catch (_: NumberParseException) {
            null
        }

    private fun String.digitsOnly(): String = filter { it.isDigit() }
}
