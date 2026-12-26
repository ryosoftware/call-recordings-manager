package com.ryosoftware.call_recordings_manager.presentation.recordings

/**
 * Step of the seek bar that [positionMillis] is in, for the haptic ticks while the user moves it:
 * about [STEPS] along the bar, but never shorter than a second, so that neither long recordings nor
 * very short ones buzz continuously.
 */
internal fun seekStep(positionMillis: Long, durationMillis: Long): Int {
    val stepMillis = maxOf(MIN_STEP_MILLIS, durationMillis / STEPS)
    return (positionMillis / stepMillis).toInt()
}

private const val MIN_STEP_MILLIS = 1_000L
private const val STEPS = 20
