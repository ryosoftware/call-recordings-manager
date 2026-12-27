package com.ryosoftware.call_recordings_manager.presentation.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.presentation.common.canMakePhoneCalls
import com.ryosoftware.call_recordings_manager.presentation.common.purposeRes
import com.ryosoftware.call_recordings_manager.presentation.common.rememberPermissionRequest
import com.ryosoftware.call_recordings_manager.presentation.common.titleRes
import com.ryosoftware.call_recordings_manager.presentation.common.withHaptic
import com.ryosoftware.call_recordings_manager.presentation.settings.PermissionUiState
import com.ryosoftware.call_recordings_manager.presentation.theme.success

/**
 * Optional permissions: status of each one and, if not granted, a way to grant it. The one for
 * calling is left out on devices that cannot make calls, which have no call button either.
 */
@Composable
fun PermissionsSection(
    permissions: List<PermissionUiState>,
    onPermissionResult: () -> Unit,
    onPermissionDenialChange: (AppPermission, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val canCall = remember(context) { context.canMakePhoneCalls() }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(stringResource(R.string.settings_permissions_title))
        permissions.filter { canCall || it.permission != AppPermission.CALL_PHONE }.forEach { state ->
            PermissionCard(state, onPermissionResult, { onPermissionDenialChange(state.permission, it) })
        }
    }
}

@Composable
private fun PermissionCard(
    state: PermissionUiState,
    onPermissionResult: () -> Unit,
    onDenialChange: (Boolean) -> Unit,
) {
    val request = rememberPermissionRequest(state.permission, state.permanentlyDenied, onDenialChange, onPermissionResult)
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(state.permission.titleRes), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(state.permission.purposeRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(
                    if (state.granted) R.string.permission_status_granted else R.string.permission_status_not_granted,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.granted) MaterialTheme.colorScheme.success else MaterialTheme.colorScheme.error,
                // 8 dp on top of the 4 dp arrangement spacing: 12 dp between the description and the status.
                modifier = Modifier.padding(top = 8.dp),
            )
            if (!state.granted) {
                // 8 dp on top of the 4 dp arrangement spacing: 12 dp between the last text and the button.
                FilledTonalButton(
                    onClick = withHaptic(request::request),
                    modifier = Modifier.align(Alignment.End).padding(top = 8.dp),
                ) {
                    Text(
                        stringResource(
                            if (request.permanentlyDenied) R.string.permission_open_app_settings else R.string.permission_grant,
                        ),
                    )
                }
            }
        }
    }
}
