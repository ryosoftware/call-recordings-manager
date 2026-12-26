package com.ryosoftware.call_recordings_manager.presentation.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext

/**
 * App theme that follows the system appearance.
 *
 * - Light/dark comes from the system setting ([isSystemInDarkTheme]) and recomposes when it changes.
 * - On Android 12+ (API 31) the Material 3 dynamic color scheme derived from the device's
 *   wallpaper/accent is used.
 * - On older versions the Material 3 baseline schemes are used; the app imposes no palette of its own.
 */
@Composable
fun CallRecordingsTheme(content: @Composable () -> Unit) {
    val darkTheme = isSystemInDarkTheme()
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme()
        else -> lightColorScheme()
    }

    MaterialTheme(colorScheme = colorScheme, content = content)
}

/**
 * Green for positive states, since Material 3 has no such color role. The variant follows the
 * scheme's own surface rather than the system setting, so it matches any scheme, dynamic ones included.
 */
val ColorScheme.success: Color
    get() = if (surface.luminance() > 0.5f) Color(0xFF146C2E) else Color(0xFF6DD58C)
