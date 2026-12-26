package com.ryosoftware.call_recordings_manager.presentation.common

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.ryosoftware.call_recordings_manager.R
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * The current date, kept up to date while the screen is visible: it is read again when the screen
 * comes back and at each local midnight.
 */
@Composable
fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                // Read on every turn: both the date and the time zone may have changed.
                val now = ZonedDateTime.now()
                today = now.toLocalDate()
                delay(DateTimeFormatting.millisUntilNextDay(now))
            }
        }
    }
    return today
}

/** The date of a recording as shown in the app, e.g. "Yesterday, Dec 25" or "Dec 16, 2025". */
@Composable
fun recordingDate(date: LocalDate, today: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0]
    val patternWithoutYear = remember(locale) { DateFormat.getBestDateTimePattern(locale, "dMMM") }
    val text = DateTimeFormatting.shortDate(date, today, patternWithoutYear, locale)
    return when (DateTimeFormatting.relativeDay(date, today)) {
        RelativeDay.TODAY -> stringResource(R.string.date_today, text)
        RelativeDay.YESTERDAY -> stringResource(R.string.date_yesterday, text)
        null -> text
    }
}
