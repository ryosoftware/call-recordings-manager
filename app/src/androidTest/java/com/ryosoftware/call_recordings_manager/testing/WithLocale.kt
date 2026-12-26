package com.ryosoftware.call_recordings_manager.testing

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/** Shows [content] with the app's texts in [locale], whatever the device language is. */
@Composable
fun WithLocale(locale: Locale, content: @Composable () -> Unit) {
    val configuration = Configuration(LocalConfiguration.current).apply { setLocale(locale) }
    val context = LocalContext.current.createConfigurationContext(configuration)
    CompositionLocalProvider(
        LocalConfiguration provides configuration,
        LocalContext provides context,
        content = content,
    )
}

val SPANISH: Locale = Locale.forLanguageTag("es-ES")
