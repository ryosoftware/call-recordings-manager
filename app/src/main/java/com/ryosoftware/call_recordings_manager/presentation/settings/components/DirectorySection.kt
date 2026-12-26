package com.ryosoftware.call_recordings_manager.presentation.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.domain.model.DirectoryStatus
import com.ryosoftware.call_recordings_manager.presentation.common.withHaptic
import com.ryosoftware.call_recordings_manager.presentation.settings.DirectoryUiState
import com.ryosoftware.call_recordings_manager.presentation.theme.success

@Composable
fun DirectorySection(
    state: DirectoryUiState,
    onPickDirectory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(stringResource(R.string.settings_directory_title))

        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_folder),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        DirectoryDescription(state)
                    }
                }

                if (state !is DirectoryUiState.Loading) {
                    FilledTonalButton(
                        onClick = withHaptic(onPickDirectory),
                        modifier = Modifier.align(Alignment.End).padding(top = 12.dp),
                    ) {
                        Text(
                            stringResource(
                                if (state is DirectoryUiState.Selected) {
                                    R.string.settings_directory_change
                                } else {
                                    R.string.settings_directory_select
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectoryDescription(state: DirectoryUiState) {
    when (state) {
        DirectoryUiState.Loading -> CircularProgressIndicator(modifier = Modifier.size(24.dp))

        DirectoryUiState.NotSelected -> {
            Text(
                stringResource(R.string.settings_directory_not_selected),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )
            Text(
                stringResource(R.string.settings_directory_default_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        is DirectoryUiState.Selected -> {
            Text(state.directory.displayPath, style = MaterialTheme.typography.bodyLarge)
            val accessible = state.directory.status == DirectoryStatus.ACCESSIBLE
            Text(
                text = stringResource(
                    when (state.directory.status) {
                        DirectoryStatus.ACCESSIBLE -> R.string.settings_directory_status_accessible
                        DirectoryStatus.NOT_FOUND -> R.string.settings_directory_status_not_found
                        DirectoryStatus.NO_PERMISSION -> R.string.settings_directory_status_no_permission
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = if (accessible) MaterialTheme.colorScheme.success else MaterialTheme.colorScheme.error,
                // 8 dp on top of the 4 dp arrangement spacing: 12 dp between the path and the status.
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { heading() },
    )
}
