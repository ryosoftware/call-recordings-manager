package com.ryosoftware.call_recordings_manager.presentation.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.domain.parser.PatternError
import com.ryosoftware.call_recordings_manager.presentation.common.withHaptic
import com.ryosoftware.call_recordings_manager.presentation.settings.PatternUiState

@Composable
fun FileNamePatternSection(
    state: PatternUiState,
    input: FileNamePatternConfig,
    onRestoreDefaultFormat: () -> Unit,
    onRegexChange: (String) -> Unit,
    onDateFormatChange: (String) -> Unit,
    onTimeFormatChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(stringResource(R.string.settings_pattern_title))

        Text(
            stringResource(R.string.settings_pattern_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PatternFields(
            input = input,
            error = state.validationError,
            onRegexChange = onRegexChange,
            onDateFormatChange = onDateFormatChange,
            onTimeFormatChange = onTimeFormatChange,
        )
        ExampleFileName(state)

        if (state.hasUnsavedChanges) {
            Text(
                text = stringResource(R.string.settings_pattern_unsaved),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Wraps onto two lines when the texts are too large for one.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            TextButton(onClick = withHaptic(onRestoreDefaultFormat), enabled = !state.isDefault) {
                Text(stringResource(R.string.settings_pattern_restore))
            }
            Button(onClick = withHaptic(onSave), enabled = state.canSave) {
                Text(stringResource(R.string.settings_pattern_save))
            }
        }
    }
}

/** A name that the pattern accepts or why there is none, announced by TalkBack when it changes. */
@Composable
private fun ExampleFileName(state: PatternUiState) {
    val example = state.exampleFileName
    Text(
        text = when {
            state.validationError != null -> stringResource(R.string.settings_pattern_example_error)
            example != null -> stringResource(R.string.settings_pattern_example, example)
            else -> stringResource(R.string.settings_pattern_example_unavailable)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = when {
            state.validationError != null -> MaterialTheme.colorScheme.error
            example != null -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun PatternFields(
    input: FileNamePatternConfig,
    error: PatternError?,
    onRegexChange: (String) -> Unit,
    onDateFormatChange: (String) -> Unit,
    onTimeFormatChange: (String) -> Unit,
) {
    CodeTextField(
        value = input.regex,
        onValueChange = onRegexChange,
        label = stringResource(R.string.settings_pattern_regex),
        error = error?.takeIf { it.isRegexError() },
        singleLine = false,
    )
    CodeTextField(
        value = input.dateFormat,
        onValueChange = onDateFormatChange,
        label = stringResource(R.string.settings_pattern_date_format),
        error = error?.takeIf { it.isDateFormatError() },
    )
    CodeTextField(
        value = input.timeFormat,
        onValueChange = onTimeFormatChange,
        label = stringResource(R.string.settings_pattern_time_format),
        error = error?.takeIf { it.isTimeFormatError() },
    )
}

@Composable
private fun CodeTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    error: PatternError? = null,
    singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = when {
            error != null -> { { Text(patternErrorMessage(error)) } }
            hint != null -> { { Text(hint) } }
            else -> null
        },
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 4,
        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

private fun PatternError.isRegexError() =
    this is PatternError.EmptyRegex || this is PatternError.InvalidRegex || this is PatternError.MissingGroups

private fun PatternError.isDateFormatError() =
    this is PatternError.InvalidDateFormat || this is PatternError.IncompleteDateFormat

private fun PatternError.isTimeFormatError() =
    this is PatternError.InvalidTimeFormat || this is PatternError.IncompleteTimeFormat
