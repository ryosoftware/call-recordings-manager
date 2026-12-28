package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.window.DialogProperties
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.presentation.common.withHaptic

/**
 * Writes, changes or deletes the comment of a recording.
 *
 * @param comment the stored one, or null if there is none: no delete button then.
 * @param onSave gets the text as typed; a blank one is for the caller to treat as no comment.
 * @param onCancel also called on system back. Tapping outside does nothing, as what was typed
 *   would be lost.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommentDialog(
    comment: String?,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    // Saved so that rotating keeps what has been typed and the cursor.
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val initial = comment.orEmpty()
        mutableStateOf(TextFieldValue(initial, selection = TextRange(initial.length)))
    }
    AlertDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.comment_title)) },
        text = {
            val focusRequester = remember { FocusRequester() }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                maxLines = 6,
            )
            // Here, not outside the dialog: the field must be there to take the focus.
            LaunchedEffect(Unit) { focusRequester.requestFocus() }
        },
        confirmButton = {
            TextButton(onClick = withHaptic { onSave(text.text) }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            // Wraps: three buttons do not fit side by side with a large font.
            FlowRow {
                if (comment != null) {
                    TextButton(
                        onClick = withHaptic(onDelete),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(R.string.action_delete))
                    }
                }
                TextButton(onClick = withHaptic(onCancel)) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}
