package com.ryosoftware.call_recordings_manager.presentation.settings.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.domain.parser.PatternError

@Composable
fun patternErrorMessage(error: PatternError): String = when (error) {
    PatternError.EmptyRegex -> stringResource(R.string.pattern_error_empty)
    is PatternError.InvalidRegex -> stringResource(R.string.pattern_error_invalid_regex, error.detail)
    is PatternError.MissingGroups -> stringResource(
        R.string.pattern_error_missing_groups,
        error.groups.sorted().joinToString { "(?<$it>…)" },
    )
    is PatternError.InvalidDateFormat -> stringResource(R.string.pattern_error_invalid_date_format, error.detail)
    PatternError.IncompleteDateFormat -> stringResource(R.string.pattern_error_incomplete_date_format)
    is PatternError.InvalidTimeFormat -> stringResource(R.string.pattern_error_invalid_time_format, error.detail)
    PatternError.IncompleteTimeFormat -> stringResource(R.string.pattern_error_incomplete_time_format)
}
