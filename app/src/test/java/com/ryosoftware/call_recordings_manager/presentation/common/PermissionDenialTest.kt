package com.ryosoftware.call_recordings_manager.presentation.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionDenialTest {

    @Test
    fun `losing the rationale with a denial is a permanent denial`() {
        assertEquals(DenialOutcome.PERMANENT, denialOutcome(granted = false, rationaleBefore = true, rationaleAfter = false))
    }

    @Test
    fun `a denial without rationale before nor after is ambiguous`() {
        assertEquals(DenialOutcome.AMBIGUOUS, denialOutcome(granted = false, rationaleBefore = false, rationaleAfter = false))
    }

    @Test
    fun `a grant or a remaining rationale is not a permanent denial`() {
        for (before in listOf(false, true)) {
            assertEquals(DenialOutcome.NOT_PERMANENT, denialOutcome(granted = true, before, rationaleAfter = false))
            assertEquals(DenialOutcome.NOT_PERMANENT, denialOutcome(granted = false, before, rationaleAfter = true))
        }
    }

    @Test
    fun `a remembered denial is outdated once granted or askable again`() {
        assertTrue(isDenialOutdated(granted = true, rationale = false))
        assertTrue(isDenialOutdated(granted = false, rationale = true))
        assertFalse(isDenialOutdated(granted = false, rationale = false))
    }

    @Test
    fun `a denial counts whether remembered or seen in this session`() {
        assertTrue(isPermanentlyDenied(remembered = true, seenThisSession = false, granted = false, rationale = false))
        assertTrue(isPermanentlyDenied(remembered = false, seenThisSession = true, granted = false, rationale = false))
        assertFalse(isPermanentlyDenied(remembered = false, seenThisSession = false, granted = false, rationale = false))
    }

    @Test
    fun `denials are ignored while the rationale is true or the permission granted`() {
        assertFalse(isPermanentlyDenied(remembered = true, seenThisSession = true, granted = false, rationale = true))
        assertFalse(isPermanentlyDenied(remembered = true, seenThisSession = true, granted = true, rationale = false))
    }
}
