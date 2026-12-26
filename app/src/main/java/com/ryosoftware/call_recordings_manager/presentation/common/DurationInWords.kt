package com.ryosoftware.call_recordings_manager.presentation.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ryosoftware.call_recordings_manager.R
import java.time.Duration

/**
 * [duration] in words, leaving out the units that are zero: "3 segundos", "4 minutos y 3 segundos",
 * "2 horas y 3 segundos", "1 hora, 5 minutos y 2 segundos". A duration under one second is
 * "0 segundos".
 */
@Composable
fun durationInWords(duration: Duration): String {
    val parts = DateTimeFormatting.durationParts(duration)
    val words = buildList {
        if (parts.hours > 0) add(pluralStringResource(R.plurals.duration_hours, parts.hours.toQuantity(), parts.hours))
        if (parts.minutes > 0) {
            add(pluralStringResource(R.plurals.duration_minutes, parts.minutes.toQuantity(), parts.minutes))
        }
        if (parts.seconds > 0 || isEmpty()) {
            add(pluralStringResource(R.plurals.duration_seconds, parts.seconds.toQuantity(), parts.seconds))
        }
    }
    return when (words.size) {
        1 -> words[0]
        2 -> stringResource(R.string.duration_join_two, words[0], words[1])
        else -> stringResource(R.string.duration_join_three, words[0], words[1], words[2])
    }
}

private fun Long.toQuantity(): Int = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
