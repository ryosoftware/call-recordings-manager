package com.ryosoftware.call_recordings_manager.presentation.common

/*
 * Android does not tell whether it will still show the dialog of a permission: it has to be
 * inferred from shouldShowRequestPermissionRationale ("rationale"), which is false both before the
 * first request and after a permanent denial. These functions hold that inference, free of Android
 * types so that it can be tested on the JVM.
 */

/** What the answer to a permission request says about future requests. */
internal enum class DenialOutcome {
    /** Certain permanent denial: worth remembering across sessions. */
    PERMANENT,

    /**
     * No rationale before nor after: either the dialog was dismissed or the permission was already
     * permanently denied. Only trusted for the current session.
     */
    AMBIGUOUS,

    /** Granted, or the dialog can be shown again. */
    NOT_PERMANENT,
}

internal fun denialOutcome(granted: Boolean, rationaleBefore: Boolean, rationaleAfter: Boolean): DenialOutcome =
    when {
        isDenialOutdated(granted, rationaleAfter) -> DenialOutcome.NOT_PERMANENT
        rationaleBefore -> DenialOutcome.PERMANENT
        else -> DenialOutcome.AMBIGUOUS
    }

/** Whether a remembered permanent denial is no longer true and must be forgotten. */
internal fun isDenialOutdated(granted: Boolean, rationale: Boolean): Boolean = granted || rationale

/** Whether to offer the system settings instead of the dialog, given the denials seen so far. */
internal fun isPermanentlyDenied(
    remembered: Boolean,
    seenThisSession: Boolean,
    granted: Boolean,
    rationale: Boolean,
): Boolean = !isDenialOutdated(granted, rationale) && (remembered || seenThisSession)
