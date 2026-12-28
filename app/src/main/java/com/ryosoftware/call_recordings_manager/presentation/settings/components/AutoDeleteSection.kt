package com.ryosoftware.call_recordings_manager.presentation.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.presentation.common.withHaptic

/**
 * Automatic deletion of old recordings.
 *
 * @param days the age set, or null while it is off.
 * @param onSetUp asks for the age, to turn it on or to change it.
 */
@Composable
fun AutoDeleteSection(
    days: Int?,
    onSetUp: () -> Unit,
    onDisable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(stringResource(R.string.settings_auto_delete_title))
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            val toggle = withHaptic { if (days == null) onSetUp() else onDisable() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = days != null, role = Role.Switch, onValueChange = { toggle() })
                    .padding(16.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.settings_auto_delete_label), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.settings_auto_delete_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // The whole row toggles it.
                Switch(checked = days != null, onCheckedChange = null)
            }
            if (days != null) {
                Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                    Text(
                        pluralStringResource(R.plurals.settings_auto_delete_age, days, days),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = withHaptic(onSetUp), modifier = Modifier.align(Alignment.End)) {
                        Text(stringResource(R.string.settings_auto_delete_change))
                    }
                }
            }
        }
    }
}
