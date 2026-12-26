package com.ryosoftware.call_recordings_manager.presentation.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Light tick: ContextClick is EFFECT_TICK on stock Android. Going through the system's touch
 * feedback instead of the Vibrator needs no permission and respects the user's setting.
 */
internal fun HapticFeedback.tick() = performHapticFeedback(HapticFeedbackType.ContextClick)

/**
 * Whether the app's haptics are on, as chosen in its settings. An own local rather than replacing
 * LocalHapticFeedback, which would also silence the haptics of the system components, e.g. text
 * selection.
 */
internal val LocalHapticsEnabled = staticCompositionLocalOf { true }

/**
 * A [tick] that does nothing while haptics are off. The lambda never changes and reads the current
 * setting, so that a long-lived effect or gesture cannot act on an old one.
 */
@Composable
internal fun rememberTick(): () -> Unit {
    val haptic by rememberUpdatedState(LocalHapticFeedback.current)
    val enabled by rememberUpdatedState(LocalHapticsEnabled.current)
    return remember { { if (enabled) haptic.tick() } }
}

/** [onClick] preceded by a tick, for every button and clickable card. */
@Composable
internal fun withHaptic(onClick: () -> Unit): () -> Unit {
    val tick = rememberTick()
    return {
        tick()
        onClick()
    }
}
