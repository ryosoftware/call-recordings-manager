package com.ryosoftware.call_recordings_manager.presentation.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.domain.model.AUTO_DELETE_DAYS_RANGE
import com.ryosoftware.call_recordings_manager.domain.model.DEFAULT_AUTO_DELETE_DAYS
import com.ryosoftware.call_recordings_manager.presentation.common.withHaptic
import com.ryosoftware.call_recordings_manager.presentation.settings.AutoDeletionPreviewState

private const val MAX_DIGITS = 4

/**
 * Asks for the age after which recordings are deleted, saying how many would be deleted now.
 *
 * @param currentDays the age in use, or null if the automatic deletion is being turned on.
 * @param onCancel also called on system back. Tapping outside does nothing.
 */
@Composable
fun AutoDeleteDialog(
    currentDays: Int?,
    preview: AutoDeletionPreviewState,
    onConfirm: (Int) -> Unit,
    onCancel: () -> Unit,
) {
    // Saved so that rotating keeps what has been typed.
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val initial = (currentDays ?: DEFAULT_AUTO_DELETE_DAYS).toString()
        mutableStateOf(TextFieldValue(initial, selection = TextRange(initial.length)))
    }
    val days = text.text.toIntOrNull()?.takeIf { it in AUTO_DELETE_DAYS_RANGE }
    AlertDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.settings_auto_delete_label)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val focusRequester = remember { FocusRequester() }
                OutlinedTextField(
                    value = text,
                    onValueChange = { new ->
                        if (new.text.length <= MAX_DIGITS && new.text.all { it in '0'..'9' }) text = new
                    },
                    label = { Text(stringResource(R.string.auto_delete_days)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                // Here, not outside the dialog: the field must be there to take the focus.
                LaunchedEffect(Unit) { focusRequester.requestFocus() }
                PreviewText(preview, days)
            }
        },
        confirmButton = {
            TextButton(
                onClick = withHaptic { days?.let(onConfirm) },
                enabled = days != null && preview is AutoDeletionPreviewState.Loaded,
            ) {
                Text(stringResource(if (currentDays == null) R.string.auto_delete_turn_on else R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = withHaptic(onCancel)) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/** What confirming would delete now; nothing while [days] is not a valid number. */
@Composable
private fun PreviewText(preview: AutoDeletionPreviewState, days: Int?) {
    val count = if (preview is AutoDeletionPreviewState.Loaded && days != null) preview.preview.count(days) else null
    val text = when {
        preview == AutoDeletionPreviewState.Loading -> stringResource(R.string.auto_delete_preview_loading)
        preview == AutoDeletionPreviewState.Unreadable -> stringResource(R.string.auto_delete_preview_unreadable)
        count == null -> return
        count == 0 -> stringResource(R.string.auto_delete_preview_none)
        else -> pluralStringResource(R.plurals.auto_delete_preview, count, count)
    }
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (count != null && count > 0) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}
